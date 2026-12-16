package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.Submission;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aviso de que uma submissão chegou a um estado terminal, do worker para a API (ADR 0006). Sem
 * código-fonte nem dados de casos de teste.
 *
 * @param testsPassed {@code 0} quando não houve resultado ({@code SYSTEM_ERROR})
 * @param testsTotal {@code 0} quando não houve resultado ({@code SYSTEM_ERROR})
 * @param submittedAt horário em que o servidor recebeu a submissão
 */
public record SubmissionEvaluated(
    UUID submissionId,
    UUID matchId,
    UUID userId,
    SubmissionStatus status,
    int testsPassed,
    int testsTotal,
    Instant submittedAt,
    Instant evaluatedAt) {

  public SubmissionEvaluated {
    Objects.requireNonNull(submissionId, "submissionId must not be null");
    Objects.requireNonNull(matchId, "matchId must not be null");
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(status, "status must not be null");
    Objects.requireNonNull(submittedAt, "submittedAt must not be null");
    if (!status.isTerminal()) {
      throw new IllegalArgumentException("Only terminal submissions are announced");
    }
    if (testsTotal < 0 || testsPassed < 0 || testsPassed > testsTotal) {
      throw new IllegalArgumentException("testsPassed must be between 0 and testsTotal");
    }
  }

  public static SubmissionEvaluated of(Submission submission) {
    ExecutionResult result = submission.getResult();
    return new SubmissionEvaluated(
        submission.getId(),
        submission.getMatchId(),
        submission.getUserId(),
        submission.getStatus(),
        result == null ? 0 : result.testsPassed(),
        result == null ? 0 : result.testsTotal(),
        submission.getSubmittedAt(),
        submission.getEvaluatedAt());
  }

  public boolean accepted() {
    return status == SubmissionStatus.ACCEPTED;
  }
}
