package com.arenacode.arenacode.submission.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.Submission;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import com.arenacode.arenacode.submission.domain.Verdict;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Laço do worker com fila, catálogo, sandbox e aviso falsos (issue #40). */
class SubmissionWorkerTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private static final String SOURCE = "class Main {}";
  private static final ResourceLimits LIMITS = new ResourceLimits(1000, 65_536);
  private static final CompiledProgram PROGRAM = new CompiledProgram(new byte[] {1});

  private final SubmissionQueue queue = mock(SubmissionQueue.class);
  private final ProblemCatalog catalog = mock(ProblemCatalog.class);
  private final SandboxClient sandbox = mock(SandboxClient.class);
  private final SubmissionResultNotifier notifier = mock(SubmissionResultNotifier.class);
  private final WorkerProperties properties =
      new WorkerProperties(
          true,
          1,
          Duration.ofSeconds(1),
          Duration.ofMinutes(5),
          3,
          Duration.ofSeconds(30),
          50,
          Path.of("unused"),
          Duration.ofSeconds(10),
          Duration.ofSeconds(30));
  private final SubmissionWorker worker =
      new SubmissionWorker(
          queue,
          catalog,
          new SubmissionJudge(sandbox),
          notifier,
          properties,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private Submission submission;
  private ClaimedSubmission claim;

  @BeforeEach
  void setUp() {
    submission =
        Submission.submit(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            ProgrammingLanguage.JAVA_21,
            SOURCE,
            null,
            NOW);
    submission.claim(NOW);
    claim =
        new ClaimedSubmission(
            submission.getId(),
            submission.getMatchId(),
            submission.getUserId(),
            submission.getProblemId(),
            ProgrammingLanguage.JAVA_21,
            SOURCE,
            1);
  }

  private void problemWithOneCase() {
    when(catalog.findJudgeData(submission.getProblemId()))
        .thenReturn(
            Optional.of(
                new ProblemCatalog.JudgeData(
                    LIMITS, List.of(new JudgeTestCase(UUID.randomUUID(), 1, "1 2", "3")))));
  }

  @Test
  void emptyQueueShouldDoNothing() {
    when(queue.claimNext(NOW)).thenReturn(Optional.empty());

    assertThat(worker.processNext()).isFalse();
    verifyNoInteractions(catalog, sandbox, notifier);
  }

  @Test
  void judgedSubmissionShouldBeStoredAndAnnounced() {
    when(queue.claimNext(NOW)).thenReturn(Optional.of(claim));
    problemWithOneCase();
    when(sandbox.compile(ProgrammingLanguage.JAVA_21, SOURCE))
        .thenReturn(CompilationOutcome.succeeded(PROGRAM, ""));
    when(sandbox.run(ProgrammingLanguage.JAVA_21, PROGRAM, "1 2", LIMITS))
        .thenReturn(RunOutcome.completed(0, "3\n", 40, 20_000));
    when(queue.complete(eq(claim), any(), eq(NOW)))
        .thenAnswer(
            call -> {
              Judgement judgement = call.getArgument(1);
              submission.complete(judgement.result(), NOW);
              return Optional.of(submission);
            });

    assertThat(worker.processNext()).isTrue();

    ArgumentCaptor<Judgement> judgement = ArgumentCaptor.forClass(Judgement.class);
    verify(queue).complete(eq(claim), judgement.capture(), eq(NOW));
    assertThat(judgement.getValue().result())
        .isEqualTo(new ExecutionResult(Verdict.ACCEPTED, 1, 1, 40, 20_000));
    assertThat(judgement.getValue().testCases()).hasSize(1);
    verify(notifier)
        .notifyEvaluated(
            new SubmissionEvaluated(
                submission.getId(),
                submission.getMatchId(),
                submission.getUserId(),
                SubmissionStatus.ACCEPTED,
                1,
                1,
                submission.getSubmittedAt(),
                NOW));
    verify(queue, never()).release(any(), anyInt(), any());
  }

  @Test
  void sandboxFailureShouldReleaseTheClaimWithoutAnnouncing() {
    when(queue.claimNext(NOW)).thenReturn(Optional.of(claim));
    problemWithOneCase();
    when(sandbox.compile(any(), any())).thenThrow(new SandboxException("docker is down"));
    when(queue.release(claim, 3, NOW))
        .thenAnswer(
            call -> {
              submission.releaseClaim(3, NOW);
              return Optional.of(submission);
            });

    assertThat(worker.processNext()).isTrue();

    verify(queue).release(claim, 3, NOW);
    verify(queue, never()).complete(any(), any(), any());
    verifyNoInteractions(notifier);
  }

  @Test
  void lastFailedAttemptShouldAnnounceTheSystemError() {
    when(queue.claimNext(NOW)).thenReturn(Optional.of(claim));
    when(catalog.findJudgeData(any())).thenReturn(Optional.empty());
    when(queue.release(claim, 3, NOW))
        .thenAnswer(
            call -> {
              submission.failWithSystemError(NOW);
              return Optional.of(submission);
            });

    worker.processNext();

    verifyNoInteractions(sandbox);
    ArgumentCaptor<SubmissionEvaluated> evaluated =
        ArgumentCaptor.forClass(SubmissionEvaluated.class);
    verify(notifier).notifyEvaluated(evaluated.capture());
    assertThat(evaluated.getValue().status()).isEqualTo(SubmissionStatus.SYSTEM_ERROR);
    assertThat(evaluated.getValue().testsTotal()).isZero();
  }

  @Test
  void resultOfALostClaimShouldBeDiscarded() {
    when(queue.claimNext(NOW)).thenReturn(Optional.of(claim));
    problemWithOneCase();
    when(sandbox.compile(any(), any())).thenReturn(CompilationOutcome.failed("error"));
    when(queue.complete(eq(claim), any(), eq(NOW))).thenReturn(Optional.empty());

    worker.processNext();

    verify(queue, never()).release(any(), anyInt(), any());
    verifyNoInteractions(notifier);
  }

  @Test
  void failureToReleaseShouldLeaveTheClaimToRecovery() {
    when(queue.claimNext(NOW)).thenReturn(Optional.of(claim));
    when(catalog.findJudgeData(any())).thenThrow(new IllegalStateException("db down"));
    when(queue.release(claim, 3, NOW)).thenThrow(new IllegalStateException("db down"));

    assertThat(worker.processNext()).isTrue();
    verifyNoInteractions(notifier);
  }

  @Test
  void recoveryShouldReleaseExpiredClaimsAndAnnounceTerminalOnes() {
    UUID requeued = UUID.randomUUID();
    UUID lost = UUID.randomUUID();
    UUID failing = UUID.randomUUID();
    Instant claimedBefore = NOW.minus(Duration.ofMinutes(5));
    when(queue.findExpiredClaims(claimedBefore, 50)).thenReturn(List.of(requeued, failing, lost));
    Submission backInQueue = running();
    backInQueue.releaseClaim(3, NOW);
    when(queue.recoverExpiredClaim(requeued, claimedBefore, 3, NOW))
        .thenReturn(Optional.of(backInQueue));
    when(queue.recoverExpiredClaim(failing, claimedBefore, 3, NOW))
        .thenThrow(new IllegalStateException("db down"));
    submission.failWithSystemError(NOW);
    when(queue.recoverExpiredClaim(lost, claimedBefore, 3, NOW))
        .thenReturn(Optional.of(submission));

    assertThat(worker.recoverExpiredClaims()).isEqualTo(2);

    ArgumentCaptor<SubmissionEvaluated> evaluated =
        ArgumentCaptor.forClass(SubmissionEvaluated.class);
    verify(notifier).notifyEvaluated(evaluated.capture());
    assertThat(evaluated.getValue().submissionId()).isEqualTo(submission.getId());
  }

  private static Submission running() {
    Submission running =
        Submission.submit(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            ProgrammingLanguage.JAVA_21,
            SOURCE,
            null,
            NOW);
    running.claim(NOW);
    return running;
  }
}
