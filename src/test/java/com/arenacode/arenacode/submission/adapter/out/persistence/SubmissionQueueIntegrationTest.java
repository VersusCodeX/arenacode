package com.arenacode.arenacode.submission.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.submission.application.ClaimedSubmission;
import com.arenacode.arenacode.submission.application.Judgement;
import com.arenacode.arenacode.submission.application.SubmissionQueue;
import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.Submission;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import com.arenacode.arenacode.submission.domain.Verdict;
import com.arenacode.arenacode.support.CommittedMatches;
import com.arenacode.arenacode.support.CommittedMatches.ActiveMatch;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Fila de submissões no PostgreSQL (ADR 0006, issue #40). Sem transação de teste: a reivindicação
 * concorrente só pode ser vista com transações reais, então os dados são gravados e apagados no
 * fim.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SubmissionQueueIntegrationTest {

  private static final String SOURCE = "class Main { public static void main(String[] a) {} }";

  /** Bem antes de qualquer submissão real: a fila entrega as do teste primeiro. */
  private static final Instant LONG_AGO = Instant.parse("2000-01-01T00:00:00Z");

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private SubmissionQueue queue;

  private CommittedMatches matches;
  private ActiveMatch match;
  private Instant now;

  @BeforeEach
  void setUp() throws Exception {
    matches = new CommittedMatches(mockMvc, jdbcTemplate);
    match = matches.activeMatch(2);
    now = Instant.now().truncatedTo(ChronoUnit.MICROS);
  }

  @AfterEach
  void tearDown() {
    matches.cleanUp();
  }

  @Test
  void concurrentWorkersShouldNeverClaimTheSameSubmission() throws Exception {
    Set<UUID> queued = new HashSet<>();
    for (int i = 0; i < 20; i++) {
      queued.add(
          matches.queuedSubmission(match, match.firstUserId(), SOURCE, LONG_AGO.plusSeconds(i)));
    }
    AtomicInteger remainingClaims = new AtomicInteger(queued.size());
    CountDownLatch start = new CountDownLatch(1);
    List<UUID> claimed = Collections.synchronizedList(new ArrayList<>());
    ExecutorService workers = Executors.newFixedThreadPool(4);
    try {
      List<Future<?>> results = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        results.add(
            workers.submit(
                () -> {
                  start.await();
                  while (remainingClaims.getAndDecrement() > 0) {
                    queue
                        .claimNext(now)
                        .map(ClaimedSubmission::submissionId)
                        .ifPresent(claimed::add);
                  }
                  return null;
                }));
      }
      start.countDown();
      for (Future<?> result : results) {
        result.get(30, TimeUnit.SECONDS);
      }
    } finally {
      workers.shutdownNow();
    }

    assertThat(claimed).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(queued);
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT DISTINCT status || ':' || execution_attempts FROM submissions"
                    + " WHERE match_id = ?",
                String.class,
                match.matchId()))
        .containsExactly("RUNNING:1");
  }

  @Test
  void completionShouldStoreTheResultOfEachCaseAndTheCompilerOutput() throws Exception {
    UUID submissionId = matches.queuedSubmission(match, match.firstUserId(), SOURCE, LONG_AGO);
    ClaimedSubmission claim = queue.claimNext(now).orElseThrow();
    assertThat(claim.submissionId()).isEqualTo(submissionId);
    assertThat(claim.attempt()).isOne();
    assertThat(claim.sourceCode()).isEqualTo(SOURCE);

    List<TestCaseOutcome> outcomes =
        List.of(
            new TestCaseOutcome(match.testCaseIds().get(0), 1, Verdict.ACCEPTED, 40, 20_000),
            new TestCaseOutcome(match.testCaseIds().get(1), 2, Verdict.WRONG_ANSWER, 55, 21_000));
    Judgement judgement =
        new Judgement(ExecutionResult.of(outcomes), outcomes, "Note: deprecated API\u0000.");

    Optional<Submission> stored = queue.complete(claim, judgement, now.plusSeconds(2));

    assertThat(stored).isPresent();
    assertThat(stored.get().getStatus()).isEqualTo(SubmissionStatus.WRONG_ANSWER);
    assertThat(stored.get().getEvaluatedAt()).isEqualTo(now.plusSeconds(2));
    assertThat(
            jdbcTemplate.queryForList(
                "SELECT t.ordinal, t.verdict, t.execution_ms, t.memory_kb, t.test_case_id"
                    + " FROM test_case_results t"
                    + " JOIN execution_results r ON r.id = t.execution_result_id"
                    + " WHERE r.submission_id = ? ORDER BY t.ordinal",
                submissionId))
        .containsExactly(
            Map.of(
                "ordinal", 1,
                "verdict", "ACCEPTED",
                "execution_ms", 40,
                "memory_kb", 20_000,
                "test_case_id", match.testCaseIds().get(0)),
            Map.of(
                "ordinal", 2,
                "verdict", "WRONG_ANSWER",
                "execution_ms", 55,
                "memory_kb", 21_000,
                "test_case_id", match.testCaseIds().get(1)));

    mockMvc
        .perform(
            get("/api/v1/submissions/{id}", submissionId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + match.firstToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WRONG_ANSWER"))
        .andExpect(jsonPath("$.result.testsPassed").value(1))
        .andExpect(jsonPath("$.compilerOutput").value("Note: deprecated API."));

    assertThat(queue.complete(claim, judgement, now.plusSeconds(3))).isEmpty();
  }

  @Test
  void compilationErrorShouldStoreOnlyTheCompilerOutput() {
    UUID submissionId = matches.queuedSubmission(match, match.firstUserId(), SOURCE, LONG_AGO);
    ClaimedSubmission claim = queue.claimNext(now).orElseThrow();

    queue.complete(
        claim,
        new Judgement(
            ExecutionResult.compilationError(2), List.of(), "Main.java:1: error: ';' expected"),
        now);

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT r.verdict || ':' || r.compiler_output FROM execution_results r"
                    + " WHERE r.submission_id = ?",
                String.class,
                submissionId))
        .isEqualTo("COMPILATION_ERROR:Main.java:1: error: ';' expected");
    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(*) FROM test_case_results t"
                    + " JOIN execution_results r ON r.id = t.execution_result_id"
                    + " WHERE r.submission_id = ?",
                Integer.class,
                submissionId))
        .isZero();
  }

  @Test
  void aStaleClaimShouldNotOverwriteANewerAttempt() {
    matches.queuedSubmission(match, match.firstUserId(), SOURCE, LONG_AGO);
    ClaimedSubmission first = queue.claimNext(now).orElseThrow();
    assertThat(queue.release(first, 3, now))
        .map(Submission::getStatus)
        .contains(SubmissionStatus.QUEUED);
    ClaimedSubmission second = queue.claimNext(now.plusSeconds(1)).orElseThrow();
    assertThat(second.submissionId()).isEqualTo(first.submissionId());
    assertThat(second.attempt()).isEqualTo(2);
    Judgement accepted = accepted();

    assertThat(queue.complete(first, accepted, now)).isEmpty();
    assertThat(queue.release(first, 3, now)).isEmpty();
    assertThat(queue.complete(second, accepted, now))
        .map(Submission::getStatus)
        .contains(SubmissionStatus.ACCEPTED);
  }

  @Test
  void releaseOnTheLastAttemptShouldEndInSystemError() {
    matches.queuedSubmission(match, match.firstUserId(), SOURCE, LONG_AGO);
    ClaimedSubmission claim = queue.claimNext(now).orElseThrow();

    Optional<Submission> failed = queue.release(claim, 1, now);

    assertThat(failed).map(Submission::getStatus).contains(SubmissionStatus.SYSTEM_ERROR);
    assertThat(queue.claimNext(now))
        .map(ClaimedSubmission::matchId)
        .isNotEqualTo(Optional.of(match.matchId()));
  }

  @Test
  void expiredClaimsShouldBeRecovered() {
    Instant claimedBefore = now.minus(Duration.ofMinutes(5));
    UUID retried = running(LONG_AGO, claimedBefore.minusSeconds(60), 1);
    UUID exhausted = running(LONG_AGO.plusSeconds(1), claimedBefore.minusSeconds(60), 3);
    UUID fresh = running(LONG_AGO.plusSeconds(2), now, 1);

    List<UUID> expired = queue.findExpiredClaims(claimedBefore, 50);

    assertThat(expired).contains(retried, exhausted).doesNotContain(fresh);
    assertThat(queue.recoverExpiredClaim(retried, claimedBefore, 3, now))
        .map(Submission::getStatus)
        .contains(SubmissionStatus.QUEUED);
    assertThat(queue.recoverExpiredClaim(exhausted, claimedBefore, 3, now))
        .map(Submission::getStatus)
        .contains(SubmissionStatus.SYSTEM_ERROR);
    assertThat(queue.recoverExpiredClaim(fresh, claimedBefore, 3, now)).isEmpty();
    assertThat(queue.recoverExpiredClaim(retried, claimedBefore, 3, now)).isEmpty();
  }

  private UUID running(Instant submittedAt, Instant claimedAt, int attempts) {
    UUID id = matches.queuedSubmission(match, match.firstUserId(), SOURCE, submittedAt);
    jdbcTemplate.update(
        "UPDATE submissions SET status = 'RUNNING', claimed_at = ?, execution_attempts = ?"
            + " WHERE id = ?",
        Timestamp.from(claimedAt),
        attempts,
        id);
    return id;
  }

  private Judgement accepted() {
    List<TestCaseOutcome> outcomes =
        List.of(
            new TestCaseOutcome(match.testCaseIds().get(0), 1, Verdict.ACCEPTED, 10, 1_000),
            new TestCaseOutcome(match.testCaseIds().get(1), 2, Verdict.ACCEPTED, 10, 1_000));
    return new Judgement(ExecutionResult.of(outcomes), outcomes, "");
  }
}
