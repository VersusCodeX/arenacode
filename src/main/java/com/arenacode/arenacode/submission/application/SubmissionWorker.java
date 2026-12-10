package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.Submission;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Consome a fila de submissões (C4 "Execution Worker", ADR 0006): reivindica, avalia no sandbox
 * fora de transação, grava o resultado e avisa a API.
 *
 * <p>Falha de infraestrutura (sandbox, problema sem dados de avaliação, erro inesperado) devolve a
 * submissão à fila; na última tentativa ela termina em {@code SYSTEM_ERROR}. Um worker que morre no
 * meio deixa a submissão {@code RUNNING}: {@link #recoverExpiredClaims} a devolve depois de {@code
 * app.worker.claim-timeout}.
 */
@Service
@Profile("worker")
public class SubmissionWorker {

  private static final Logger log = LoggerFactory.getLogger(SubmissionWorker.class);

  private final SubmissionQueue queue;
  private final ProblemCatalog problemCatalog;
  private final SubmissionJudge judge;
  private final SubmissionResultNotifier notifier;
  private final WorkerProperties properties;
  private final Clock clock;

  public SubmissionWorker(
      SubmissionQueue queue,
      ProblemCatalog problemCatalog,
      SubmissionJudge judge,
      SubmissionResultNotifier notifier,
      WorkerProperties properties,
      Clock clock) {
    this.queue = queue;
    this.problemCatalog = problemCatalog;
    this.judge = judge;
    this.notifier = notifier;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Reivindica e avalia a próxima submissão da fila.
   *
   * @return {@code false} se a fila estava vazia
   */
  public boolean processNext() {
    Optional<ClaimedSubmission> claim = queue.claimNext(clock.instant());
    claim.ifPresent(this::process);
    return claim.isPresent();
  }

  /**
   * Devolve à fila, ou encerra em {@code SYSTEM_ERROR}, as submissões reivindicadas há mais de
   * {@code app.worker.claim-timeout}.
   *
   * @return quantas foram recuperadas
   */
  public int recoverExpiredClaims() {
    Instant claimedBefore = clock.instant().minus(properties.claimTimeout());
    int recovered = 0;
    for (UUID submissionId :
        queue.findExpiredClaims(claimedBefore, properties.recoveryBatchSize())) {
      try {
        Optional<Submission> submission =
            queue.recoverExpiredClaim(
                submissionId, claimedBefore, properties.maxAttempts(), clock.instant());
        if (submission.isPresent()) {
          recovered++;
          log.warn(
              "Recovered expired claim of submission {}: now {}",
              submissionId,
              submission.get().getStatus());
          announceIfTerminal(submission.get());
        }
      } catch (RuntimeException e) {
        log.warn("Could not recover expired claim of submission {}", submissionId, e);
      }
    }
    return recovered;
  }

  private void process(ClaimedSubmission claim) {
    Optional<Submission> stored;
    try {
      stored = queue.complete(claim, judge(claim), clock.instant());
      if (stored.isEmpty()) {
        log.warn("Claim no longer held, result discarded: {}", claim);
      }
    } catch (RuntimeException e) {
      log.warn("Could not judge {}; releasing it", claim, e);
      stored = release(claim);
    }
    stored.ifPresent(this::announceIfTerminal);
  }

  private Judgement judge(ClaimedSubmission claim) {
    ProblemCatalog.JudgeData data =
        problemCatalog
            .findJudgeData(claim.problemId())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Problem %s has no judge data".formatted(claim.problemId())));
    return judge.judge(
        new JudgeRequest(claim.language(), claim.sourceCode(), data.limits(), data.testCases()));
  }

  private Optional<Submission> release(ClaimedSubmission claim) {
    try {
      return queue.release(claim, properties.maxAttempts(), clock.instant());
    } catch (RuntimeException e) {
      // A reivindicação expira e a recuperação a devolve à fila.
      log.error("Could not release {}", claim, e);
      return Optional.empty();
    }
  }

  private void announceIfTerminal(Submission submission) {
    if (submission.isTerminal()) {
      notifier.notifyEvaluated(SubmissionEvaluated.of(submission));
    }
  }
}
