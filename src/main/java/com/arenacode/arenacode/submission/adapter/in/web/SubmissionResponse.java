package com.arenacode.arenacode.submission.adapter.in.web;

import com.arenacode.arenacode.submission.application.SubmissionService.SubmissionView;
import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.Submission;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import com.arenacode.arenacode.submission.domain.Verdict;
import java.time.Instant;
import java.util.UUID;

/**
 * Estado de uma submissão para o seu dono. Não inclui o código-fonte nem dados de casos de teste
 * privados. {@code result} fica nulo enquanto a submissão não foi avaliada.
 */
public record SubmissionResponse(
    UUID id,
    UUID matchId,
    UUID problemId,
    ProgrammingLanguage language,
    SubmissionStatus status,
    Instant submittedAt,
    Instant evaluatedAt,
    ResultResponse result,
    String compilerOutput) {

  static SubmissionResponse from(Submission submission) {
    return from(submission, null);
  }

  static SubmissionResponse from(SubmissionView view) {
    return from(view.submission(), view.compilerOutput());
  }

  private static SubmissionResponse from(Submission submission, String compilerOutput) {
    ExecutionResult result = submission.getResult();
    return new SubmissionResponse(
        submission.getId(),
        submission.getMatchId(),
        submission.getProblemId(),
        submission.getLanguage(),
        submission.getStatus(),
        submission.getSubmittedAt(),
        submission.getEvaluatedAt(),
        result == null ? null : ResultResponse.from(result),
        compilerOutput);
  }

  /** Resultado agregado da execução. */
  public record ResultResponse(
      Verdict verdict, int testsPassed, int testsTotal, Integer executionMs, Integer memoryKb) {

    static ResultResponse from(ExecutionResult result) {
      return new ResultResponse(
          result.verdict(),
          result.testsPassed(),
          result.testsTotal(),
          result.executionMs(),
          result.memoryKb());
    }
  }
}
