package com.arenacode.arenacode.submission.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.match.adapter.in.websocket.MatchTopics;
import com.arenacode.arenacode.submission.application.CompilationOutcome;
import com.arenacode.arenacode.submission.application.CompiledProgram;
import com.arenacode.arenacode.submission.application.ProblemCatalog;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import com.arenacode.arenacode.submission.application.RunOutcome;
import com.arenacode.arenacode.submission.application.SandboxClient;
import com.arenacode.arenacode.submission.application.SubmissionJudge;
import com.arenacode.arenacode.submission.application.SubmissionQueue;
import com.arenacode.arenacode.submission.application.SubmissionWorker;
import com.arenacode.arenacode.submission.application.WorkerProperties;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.support.CommittedMatches;
import com.arenacode.arenacode.support.CommittedMatches.ActiveMatch;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/**
 * Placar ao vivo e resultado final de ponta a ponta (issue #41): dois jogadores assinam a partida
 * por STOMP, cada um submete, o worker avalia, os dois recebem o progresso e o fim da partida, e o
 * resultado fica consultável. Nenhuma mensagem leva código-fonte nem dados dos casos de teste.
 *
 * <p>O worker é montado à mão e entrega o aviso direto ao ouvinte desta API, sem passar pelo Redis:
 * pelo Redis, outro contexto Spring em cache poderia aplicar o resultado antes deste, e os eventos
 * sairiam pelo broker dele. O caminho pelo Redis é coberto por {@link
 * SubmissionResultFlowIntegrationTest}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchScoreboardIntegrationTest {

  private static final long TIMEOUT_SECONDS = 10;
  private static final String SECRET_INPUT = "secret-input-" + UUID.randomUUID();
  private static final String SECRET_OUTPUT = "secret-output-" + UUID.randomUUID();
  private static final String CORRECT_MARKER = "correct-" + UUID.randomUUID();
  private static final String WRONG_MARKER = "wrong-" + UUID.randomUUID();

  @LocalServerPort private int port;
  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private SubmissionQueue queue;
  @Autowired private ProblemCatalog problemCatalog;
  @Autowired private WorkerProperties workerProperties;
  @Autowired private Clock clock;
  @Autowired private SubmissionEvaluatedListener listener;

  @Autowired
  @Qualifier("simpleBrokerMessageHandler")
  private AbstractBrokerMessageHandler broker;

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final List<StompSession> sessions = new ArrayList<>();
  private CommittedMatches matches;
  private WebSocketStompClient stompClient;

  @BeforeEach
  void setUp() {
    matches = new CommittedMatches(mockMvc, jdbcTemplate);
    stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    stompClient.setMessageConverter(new SimpleMessageConverter());
  }

  @AfterEach
  void tearDown() {
    try {
      sessions.forEach(StompSession::disconnect);
      stompClient.stop();
    } finally {
      matches.cleanUp();
    }
  }

  /** Bob erra, Alice acerta: os dois acompanham o placar, a partida termina e Alice vence. */
  @Test
  void bothPlayersShouldFollowTheScoreboardUntilTheResult() throws Exception {
    ActiveMatch match = matches.activeMatch(2);
    jdbcTemplate.update(
        "UPDATE test_cases SET input = ?, expected_output = ? WHERE problem_id = ?",
        SECRET_INPUT,
        SECRET_OUTPUT,
        match.problemId());
    String alice = match.firstUserId().toString();
    String bob = match.secondUserId().toString();
    BlockingQueue<String> aliceEvents = subscribe(match.firstToken(), match.matchId());
    BlockingQueue<String> bobEvents = subscribe(match.secondToken(), match.matchId());
    awaitSubscribers(match.matchId(), 2);
    SubmissionWorker worker = worker();

    submit(match.secondToken(), match.matchId(), source(WRONG_MARKER));
    assertThat(worker.processNext()).isTrue();

    JsonNode bobProgress = snapshot(match.firstToken(), match.matchId()).at("/players/1");
    assertThat(bobProgress.get("testsPassed").asInt()).isZero();
    assertThat(bobProgress.get("testsTotal").asInt()).isEqualTo(2);
    assertThat(bobProgress.get("lastVerdict").asText()).isEqualTo("WRONG_ANSWER");
    assertThat(bobProgress.get("evaluating").asBoolean()).isFalse();

    submit(match.firstToken(), match.matchId(), source(CORRECT_MARKER));
    assertThat(worker.processNext()).isTrue();

    for (BlockingQueue<String> messages : List.of(aliceEvents, bobEvents)) {
      List<String> raw = take(messages, 5);
      List<JsonNode> events = new ArrayList<>();
      for (String message : raw) {
        events.add(objectMapper.readTree(message));
      }
      assertThat(events)
          .extracting(event -> event.get("type").asText())
          .containsExactly(
              "SUBMISSION_RECEIVED",
              "SUBMISSION_EVALUATED",
              "SUBMISSION_RECEIVED",
              "SUBMISSION_EVALUATED",
              "MATCH_FINISHED");
      long first = events.getFirst().get("sequence").asLong();
      assertThat(events)
          .extracting(event -> event.get("sequence").asLong())
          .containsExactly(first, first + 1, first + 2, first + 3, first + 4);
      assertThat(events)
          .extracting(event -> event.at("/payload/userId").asText(null))
          .containsExactly(bob, bob, alice, alice, null);
      assertThat(events.get(1).at("/payload/verdict").asText()).isEqualTo("WRONG_ANSWER");
      assertThat(events.get(1).at("/payload/testsPassed").asInt()).isZero();
      assertThat(events.get(1).at("/payload/submittedAt").asText())
          .isEqualTo(events.get(0).get("occurredAt").asText());
      assertThat(events.get(3).at("/payload/verdict").asText()).isEqualTo("ACCEPTED");
      assertThat(events.get(3).at("/payload/testsPassed").asInt()).isEqualTo(2);
      assertThat(String.join("\n", raw))
          .doesNotContain(CORRECT_MARKER, WRONG_MARKER, "class Main", SECRET_INPUT, SECRET_OUTPUT);
    }

    JsonNode result = result(match.secondToken(), match.matchId());
    assertThat(result.get("winnerUserId").asText()).isEqualTo(alice);
    assertThat(result.get("draw").asBoolean()).isFalse();
    assertThat(result.at("/players/0/displayName").asText()).isEqualTo("Alice");
    assertThat(result.at("/players/1/displayName").asText()).isEqualTo("Bob");
    assertThat(result.at("/players/0/result").asText()).isEqualTo("WIN");
    assertThat(result.at("/players/0/testsPassed").asInt()).isEqualTo(2);
    assertThat(result.at("/players/0/submissions/0/status").asText()).isEqualTo("ACCEPTED");
    assertThat(result.at("/players/1/result").asText()).isEqualTo("LOSS");
    assertThat(result.at("/players/1/submissions/0/status").asText()).isEqualTo("WRONG_ANSWER");
    assertThat(result.toString())
        .doesNotContain(CORRECT_MARKER, WRONG_MARKER, SECRET_INPUT, SECRET_OUTPUT);
  }

  private SubmissionWorker worker() {
    return new SubmissionWorker(
        queue,
        problemCatalog,
        new SubmissionJudge(new FakeSandbox()),
        listener::handle,
        workerProperties,
        clock);
  }

  private static String source(String marker) {
    return "public class Main { // " + marker + "\n}";
  }

  private void submit(String token, UUID matchId, String source) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/submissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        objectMapper
                            .createObjectNode()
                            .put("matchId", matchId.toString())
                            .put("language", "JAVA_21")
                            .put("sourceCode", source))))
        .andExpect(status().isAccepted());
  }

  private JsonNode snapshot(String token, UUID matchId) throws Exception {
    return getJson("/api/v1/matches/{id}", token, matchId);
  }

  private JsonNode result(String token, UUID matchId) throws Exception {
    return getJson("/api/v1/matches/{id}/result", token, matchId);
  }

  private JsonNode getJson(String path, String token, UUID matchId) throws Exception {
    return objectMapper.readTree(
        mockMvc
            .perform(get(path, matchId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private BlockingQueue<String> subscribe(String accessToken, UUID matchId) throws Exception {
    String handshakeToken =
        objectMapper
            .readTree(
                mockMvc
                    .perform(
                        post("/api/v1/auth/websocket-token")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get("token")
            .asText();
    StompSession session =
        stompClient
            .connectAsync(
                "ws://localhost:" + port + "/ws?token=" + handshakeToken,
                new StompSessionHandlerAdapter() {})
            .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    sessions.add(session);
    BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    session.subscribe(
        MatchTopics.of(matchId),
        new StompFrameHandler() {
          @Override
          public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
          }

          @Override
          public void handleFrame(StompHeaders headers, Object payload) {
            messages.add(new String((byte[]) payload, StandardCharsets.UTF_8));
          }
        });
    return messages;
  }

  private static List<String> take(BlockingQueue<String> messages, int count)
      throws InterruptedException {
    List<String> taken = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      String message = messages.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
      assertThat(message).as("event %d of %d", i + 1, count).isNotNull();
      taken.add(message);
    }
    return taken;
  }

  /** O broker simples não confirma SUBSCRIBE; espera a assinatura aparecer no registro dele. */
  private void awaitSubscribers(UUID matchId, int expected) throws InterruptedException {
    SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
    accessor.setDestination(MatchTopics.of(matchId));
    var probe = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    long deadline = System.nanoTime() + Duration.ofSeconds(TIMEOUT_SECONDS).toNanos();
    while (System.nanoTime() < deadline) {
      int subscribers =
          ((SimpleBrokerMessageHandler) broker)
              .getSubscriptionRegistry().findSubscriptions(probe).values().stream()
                  .mapToInt(List::size)
                  .sum();
      if (subscribers >= expected) {
        return;
      }
      Thread.sleep(20);
    }
    throw new AssertionError("Subscriptions were not registered in time");
  }

  /** Compila qualquer código; a "execução" só acerta a saída esperada com o código correto. */
  private static final class FakeSandbox implements SandboxClient {

    @Override
    public CompilationOutcome compile(ProgrammingLanguage language, String sourceCode) {
      return CompilationOutcome.succeeded(
          new CompiledProgram(sourceCode.getBytes(StandardCharsets.UTF_8)), "");
    }

    @Override
    public RunOutcome run(
        ProgrammingLanguage language,
        CompiledProgram program,
        String input,
        ResourceLimits limits) {
      String source = new String(program.content(), StandardCharsets.UTF_8);
      String output = source.contains(CORRECT_MARKER) ? SECRET_OUTPUT : "nope";
      return RunOutcome.completed(0, output + "\n", 15, 10_000);
    }
  }
}
