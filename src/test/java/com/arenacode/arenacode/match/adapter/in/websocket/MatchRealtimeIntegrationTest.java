package com.arenacode.arenacode.match.adapter.in.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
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
import org.springframework.messaging.simp.SimpMessagingTemplate;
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
 * WebSocket de ponta a ponta com um cliente STOMP real (issue #37). O servidor roda em outra
 * thread, então os dados são gravados de verdade e apagados no fim de cada teste.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchRealtimeIntegrationTest {

  private static final long TIMEOUT_SECONDS = 10;

  @LocalServerPort private int port;
  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private SimpMessagingTemplate messagingTemplate;

  @Autowired
  @Qualifier("simpleBrokerMessageHandler")
  private AbstractBrokerMessageHandler broker;

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final List<UUID> users = new ArrayList<>();
  private final List<StompSession> sessions = new ArrayList<>();
  private UUID problemId;
  private WebSocketStompClient stompClient;

  @BeforeEach
  void setUp() {
    problemId =
        jdbcTemplate.queryForObject(
            "INSERT INTO problems (slug, title, statement, difficulty, status, published_at)"
                + " VALUES (?, 'Soma', 'Some dois inteiros.', 'EASY', 'PUBLISHED', NOW())"
                + " RETURNING id",
            UUID.class,
            "realtime-test-" + UUID.randomUUID());
    jdbcTemplate.update(
        "INSERT INTO test_cases (problem_id, ordinal, input, expected_output, visibility)"
            + " VALUES (?, 1, 'secret-input', 'secret-output', 'PRIVATE')",
        problemId);
    stompClient = new WebSocketStompClient(new StandardWebSocketClient());
    stompClient.setMessageConverter(new SimpleMessageConverter());
  }

  @AfterEach
  void tearDown() {
    try {
      for (StompSession session : sessions) {
        try {
          session.disconnect();
        } catch (RuntimeException e) {
          // O servidor já encerrou a conexão (por exemplo, depois de um ERROR).
        }
      }
      stompClient.stop();
    } finally {
      // Partidas antes de usuários: match_players referencia users sem cascata.
      jdbcTemplate.update("DELETE FROM matches WHERE problem_id = ?", problemId);
      jdbcTemplate.update("DELETE FROM problems WHERE id = ?", problemId);
      for (UUID userId : users) {
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
      }
    }
  }

  @Test
  void handshakeWithoutAValidHandshakeTokenShouldBeRefused() throws Exception {
    String accessToken = guest("Alice").accessToken();

    assertThatThrownBy(() -> connect(null)).hasMessageContaining("401");
    assertThatThrownBy(() -> connect("not-a-token")).hasMessageContaining("401");
    assertThatThrownBy(() -> connect(accessToken)).hasMessageContaining("401");
  }

  @Test
  void handshakeTokenShouldNotWorkOnTheHttpApi() throws Exception {
    String handshakeToken = handshakeToken(guest("Alice").accessToken());

    mockMvc
        .perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + handshakeToken))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void playersAndSpectatorsShouldReceiveEventsInOrder() throws Exception {
    Guest alice = guest("Alice");
    Guest bob = guest("Bob");
    Guest carol = guest("Carol");
    String matchId = createRoom(alice, "PUBLIC").at("/match/id").asText();

    Subscription aliceEvents = subscribe(connect(handshakeToken(alice.accessToken())), matchId);
    Subscription carolEvents = subscribe(connect(handshakeToken(carol.accessToken())), matchId);
    awaitSubscribers(matchId, 2);

    join(bob, matchId, null);
    ready(alice, matchId);
    ready(bob, matchId);

    for (Subscription subscription : List.of(aliceEvents, carolEvents)) {
      List<JsonNode> events = subscription.take(4);
      assertThat(events)
          .extracting(event -> event.get("sequence").asLong())
          .containsExactly(2L, 3L, 4L, 5L);
      assertThat(events)
          .extracting(event -> event.get("type").asText())
          .containsExactly("PLAYER_JOINED", "PLAYER_READY", "PLAYER_READY", "MATCH_STARTED");
      assertThat(events)
          .allSatisfy(event -> assertThat(event.get("matchId").asText()).isEqualTo(matchId));
      assertThat(events.get(0).at("/payload/userId").asText()).isEqualTo(bob.userId().toString());
      assertThat(events.get(0).at("/payload/side").asText()).isEqualTo("PLAYER_TWO");
      assertThat(events.get(3).at("/payload/problemId").asText()).isEqualTo(problemId.toString());
      assertThat(events.get(3).at("/payload/endsAt").isTextual()).isTrue();
      assertThat(events.toString()).doesNotContain("secret-input", "secret-output");
    }

    JsonNode snapshot = snapshot(carol, matchId);
    assertThat(snapshot.get("lastEventSequence").asLong()).isEqualTo(5);
    assertThat(snapshot.get("players"))
        .allSatisfy(player -> assertThat(player.get("testsPassed").asInt()).isZero());
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT sequence_number FROM match_events WHERE match_id = ?::uuid"
                    + " ORDER BY sequence_number",
                Long.class,
                matchId))
        .containsExactly(1L, 2L, 3L, 4L, 5L);
  }

  @Test
  void messagesShouldReachEachSessionInPublishOrder() throws Exception {
    // O canal de saída do broker usa um pool de threads; sem preservePublishOrder, mensagens
    // seguidas para a mesma sessão trocavam de lugar (issue #64).
    Guest alice = guest("Alice");
    String matchId = createRoom(alice, "PUBLIC").at("/match/id").asText();
    Subscription events = subscribe(connect(handshakeToken(alice.accessToken())), matchId);
    awaitSubscribers(matchId, 1);

    int count = 500;
    for (int i = 1; i <= count; i++) {
      Object payload = Map.of("sequence", i);
      messagingTemplate.convertAndSend(MatchTopics.PREFIX + matchId, payload);
    }

    assertThat(events.take(count))
        .extracting(event -> event.get("sequence").asInt())
        .isSorted()
        .doesNotHaveDuplicates();
  }

  @Test
  void subscribingToSomeoneElsesPrivateRoomShouldBeRefused() throws Exception {
    Guest alice = guest("Alice");
    Guest mallory = guest("Mallory");
    String matchId = createRoom(alice, "PRIVATE").at("/match/id").asText();
    Connection connection = connect(handshakeToken(mallory.accessToken()));

    connection.session().subscribe(MatchTopics.PREFIX + matchId, new IgnoringHandler());

    StompHeaders error = connection.error().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    assertThat(error.getFirst("message")).isEqualTo("Access denied");
    awaitDisconnected(connection.session());
  }

  @Test
  void subscribingToAnythingButAMatchTopicShouldBeRefused() throws Exception {
    Connection connection = connect(handshakeToken(guest("Alice").accessToken()));

    connection.session().subscribe("/topic/matches", new IgnoringHandler());

    assertThat(connection.error().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getFirst("message"))
        .isEqualTo("Access denied");
  }

  @Test
  void clientsShouldNotSendMessages() throws Exception {
    Guest alice = guest("Alice");
    String matchId = createRoom(alice, "PUBLIC").at("/match/id").asText();
    Connection connection = connect(handshakeToken(alice.accessToken()));

    connection
        .session()
        .send(
            MatchTopics.PREFIX + matchId,
            "{\"type\":\"MATCH_FINISHED\"}".getBytes(StandardCharsets.UTF_8));

    assertThat(connection.error().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getFirst("message"))
        .isEqualTo("Access denied");
    awaitDisconnected(connection.session());
  }

  private record Guest(UUID userId, String accessToken) {}

  private record Connection(StompSession session, CompletableFuture<StompHeaders> error) {}

  private record Subscription(BlockingQueue<String> messages, ObjectMapper mapper) {
    List<JsonNode> take(int count) throws Exception {
      List<JsonNode> events = new ArrayList<>();
      for (int i = 0; i < count; i++) {
        String message = messages.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(message).as("event %d of %d", i + 1, count).isNotNull();
        events.add(mapper.readTree(message));
      }
      return events;
    }
  }

  private Connection connect(String handshakeToken) throws Exception {
    String url =
        "ws://localhost:"
            + port
            + "/ws"
            + (handshakeToken == null ? "" : "?token=" + handshakeToken);
    CompletableFuture<StompHeaders> error = new CompletableFuture<>();
    StompSession session =
        stompClient
            .connectAsync(
                url,
                new StompSessionHandlerAdapter() {
                  @Override
                  public void handleFrame(StompHeaders headers, Object payload) {
                    error.complete(headers);
                  }
                })
            .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    sessions.add(session);
    return new Connection(session, error);
  }

  private Subscription subscribe(Connection connection, String matchId) {
    BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    connection
        .session()
        .subscribe(
            MatchTopics.PREFIX + matchId,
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
    return new Subscription(messages, objectMapper);
  }

  /** O broker simples não confirma SUBSCRIBE; espera a assinatura aparecer no registro dele. */
  private void awaitSubscribers(String matchId, int expected) throws InterruptedException {
    SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
    accessor.setDestination(MatchTopics.PREFIX + matchId);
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

  private static void awaitDisconnected(StompSession session) throws InterruptedException {
    long deadline = System.nanoTime() + Duration.ofSeconds(TIMEOUT_SECONDS).toNanos();
    while (session.isConnected() && System.nanoTime() < deadline) {
      Thread.sleep(20);
    }
    assertThat(session.isConnected()).isFalse();
  }

  private Guest guest(String name) throws Exception {
    JsonNode body =
        json(
            mockMvc
                .perform(
                    post("/api/v1/auth/guest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    UUID userId = UUID.fromString(body.at("/user/id").asText());
    users.add(userId);
    return new Guest(userId, body.get("accessToken").asText());
  }

  private String handshakeToken(String accessToken) throws Exception {
    JsonNode body =
        json(
            mockMvc
                .perform(
                    post("/api/v1/auth/websocket-token")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    assertThat(body.get("expiresAt").isTextual()).isTrue();
    return body.get("token").asText();
  }

  private JsonNode createRoom(Guest owner, String visibility) throws Exception {
    JsonNode room =
        json(
            mockMvc
                .perform(
                    post("/api/v1/matches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"" + visibility + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
    return room;
  }

  private void join(Guest guest, String matchId, String inviteToken) throws Exception {
    var request =
        post("/api/v1/matches/{id}/join", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + guest.accessToken());
    if (inviteToken != null) {
      request
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"inviteToken\":\"" + inviteToken + "\"}");
    }
    mockMvc.perform(request).andExpect(status().isOk());
  }

  private void ready(Guest guest, String matchId) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/matches/{id}/ready", matchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + guest.accessToken()))
        .andExpect(status().isOk());
  }

  private JsonNode snapshot(Guest guest, String matchId) throws Exception {
    return json(
        mockMvc
            .perform(
                get("/api/v1/matches/{id}", matchId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + guest.accessToken()))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
  }

  private JsonNode json(String body) throws Exception {
    return objectMapper.readTree(body);
  }

  private static final class IgnoringHandler implements StompFrameHandler {
    @Override
    public Type getPayloadType(StompHeaders headers) {
      return byte[].class;
    }

    @Override
    public void handleFrame(StompHeaders headers, Object payload) {}
  }
}
