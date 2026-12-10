package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.util.Objects;
import java.util.UUID;

/**
 * Submissão reivindicada por um worker. {@code attempt} identifica a reivindicação: o resultado só
 * é gravado se a submissão ainda estiver {@code RUNNING} com esse mesmo número de tentativa, de
 * modo que um worker lento não sobrescreve uma nova tentativa.
 */
public record ClaimedSubmission(
    UUID submissionId,
    UUID matchId,
    UUID userId,
    UUID problemId,
    ProgrammingLanguage language,
    String sourceCode,
    int attempt) {

  public ClaimedSubmission {
    Objects.requireNonNull(submissionId, "submissionId must not be null");
    Objects.requireNonNull(language, "language must not be null");
    Objects.requireNonNull(sourceCode, "sourceCode must not be null");
  }

  /** Sem o código-fonte, que não vai para logs. */
  @Override
  public String toString() {
    return "ClaimedSubmission[submissionId=%s, matchId=%s, attempt=%d]"
        .formatted(submissionId, matchId, attempt);
  }
}
