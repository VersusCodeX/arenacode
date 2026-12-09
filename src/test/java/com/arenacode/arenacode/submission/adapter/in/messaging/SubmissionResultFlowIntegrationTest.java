package com.arenacode.arenacode.submission.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.submission.adapter.out.sandbox.DockerSandboxClient;
import com.arenacode.arenacode.submission.adapter.out.sandbox.SandboxProperties;
import com.arenacode.arenacode.submission.application.CompilationOutcome;
import com.arenacode.arenacode.submission.application.CompiledProgram;
import com.arenacode.arenacode.submission.application.ProblemCatalog;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import com.arenacode.arenacode.submission.application.RunOutcome;
import com.arenacode.arenacode.submission.application.SandboxClient;
import com.arenacode.arenacode.submission.application.SubmissionJudge;
import com.arenacode.arenacode.submission.application.SubmissionQueue;
import com.arenacode.arenacode.submission.application.SubmissionResultNotifier;
import com.arenacode.arenacode.submission.application.SubmissionWorker;
import com.arenacode.arenacode.submission.application.WorkerProperties;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.support.CommittedMatches;
import com.arenacode.arenacode.support.CommittedMatches.ActiveMatch;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Caminho completo de uma submissão (issue #40): API → fila → worker → resultado gravado → aviso no
 * Redis → ouvinte da API → evento {@code SUBMISSION_EVALUATED} e fim da partida. O worker roda aqui
 * mesmo, montado à mão sobre os beans da API; os dados são gravados de verdade e apagados no fim.
 *
 * <p>O mesmo aviso chega a todo contexto Spring em cache que esteja ouvindo o canal, então os
 * eventos são verificados em ordem, sem exigir que apareçam uma vez só.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SubmissionResultFlowIntegrationTest {

  private static final Duration TIMEOUT = Duration.ofSeconds(15);

  private static final String CORRECT =
      """
      import java.util.Scanner;
      public class Main {
        public static void main(String[] args) {
          Scanner in = new Scanner(System.in);
          System.out.println(in.nextInt() + in.nextInt());
        }
      }
      """;

  private static final String WRONG =
      """
      public class Main {
        public static void main(String[] args) {
          System.out.println(42);
        }
      }
      """;

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private SubmissionQueue queue;
  @Autowired private ProblemCatalog problemCatalog;
  @Autowired private SubmissionResultNotifier notifier;
  @Autowired private WorkerProperties workerProperties;
  @Autowired private SandboxProperties sandboxProperties;
  @Autowired private Clock clock;
  @Autowired private RedisMessageListenerContainer listenerContainer;

  private CommittedMatches matches;

  @BeforeEach
  void setUp() {
    matches = new CommittedMatches(mockMvc, jdbcTemplate);
  }

  @AfterEach
  void tearDown() {
    matches.cleanUp();
  }

  @Test
  void evaluatedSubmissionsShouldReachTheMatch() throws Exception {
    playMatch(worker(new FakeSandbox()));
  }

  @Test
  @Tag("sandbox")
  void evaluatedSubmissionsShouldReachTheMatchWithTheRealSandbox() throws Exception {
    playMatch(worker(new DockerSandboxClient(sandboxProperties)));
  }

  /** Bob erra, Alice acerta: a partida para na solução aceita e Alice vence. */
  private void playMatch(SubmissionWorker worker) throws Exception {
    await("listener subscribed", listenerContainer::isListening);
    ActiveMatch match = matches.activeMatch(2);
    String alice = match.firstUserId().toString();
    String bob = match.secondUserId().toString();

    submit(match.secondToken(), match.matchId(), WRONG);
    assertThat(worker.processNext()).isTrue();
    await("Bob's result", () -> evaluatedEvents(match).contains(bob + ":WRONG_ANSWER:0/2"));
    assertThat(matchStatus(match)).isEqualTo("ACTIVE");

    submit(match.firstToken(), match.matchId(), CORRECT);
    assertThat(worker.processNext()).isTrue();
    await("match finished", () -> "FINISHED".equals(matchStatus(match)));

    assertThat(evaluatedEvents(match))
        .containsSubsequence(bob + ":WRONG_ANSWER:0/2", alice + ":ACCEPTED:2/2");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT type FROM match_events WHERE match_id = ? ORDER BY sequence_number",
                String.class,
                match.matchId()))
        .containsSubsequence("MATCH_STARTED", "SUBMISSION_EVALUATED", "MATCH_FINISHED")
        .endsWith("MATCH_FINISHED");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT user_id || ':' || result FROM match_players WHERE match_id = ?",
                String.class,
                match.matchId()))
        .containsExactlyInAnyOrder(alice + ":WIN", bob + ":LOSS");
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT status FROM submissions WHERE match_id = ? ORDER BY submitted_at",
                String.class,
                match.matchId()))
        .containsExactly("WRONG_ANSWER", "ACCEPTED");
  }

  private SubmissionWorker worker(SandboxClient sandbox) {
    return new SubmissionWorker(
        queue, problemCatalog, new SubmissionJudge(sandbox), notifier, workerProperties, clock);
  }

  private void submit(String token, UUID matchId, String source) throws Exception {
    String body =
        "{\"matchId\":\"%s\",\"language\":\"JAVA_21\",\"sourceCode\":%s}"
            .formatted(matchId, quote(source));
    mockMvc
        .perform(
            post("/api/v1/submissions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isAccepted());
  }

  /** {@code userId:veredito:passados/total} de cada {@code SUBMISSION_EVALUATED}, em ordem. */
  private List<String> evaluatedEvents(ActiveMatch match) {
    return jdbcTemplate.queryForList(
        "SELECT (payload->>'userId') || ':' || (payload->>'verdict') || ':'"
            + " || (payload->>'testsPassed') || '/' || (payload->>'testsTotal')"
            + " FROM match_events WHERE match_id = ? AND type = 'SUBMISSION_EVALUATED'"
            + " ORDER BY sequence_number",
        String.class,
        match.matchId());
  }

  private String matchStatus(ActiveMatch match) {
    return jdbcTemplate.queryForObject(
        "SELECT status FROM matches WHERE id = ?", String.class, match.matchId());
  }

  private static void await(String what, BooleanSupplier condition) throws InterruptedException {
    long deadline = System.nanoTime() + TIMEOUT.toNanos();
    while (!condition.getAsBoolean()) {
      if (System.nanoTime() > deadline) {
        throw new AssertionError("Timed out waiting for " + what);
      }
      Thread.sleep(50);
    }
  }

  private static String quote(String text) {
    return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
  }

  /** Compila qualquer código; a "execução" soma a entrada só para o código correto. */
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
      return RunOutcome.completed(0, source.equals(CORRECT) ? "3\n" : "42\n", 15, 10_000);
    }
  }
}
