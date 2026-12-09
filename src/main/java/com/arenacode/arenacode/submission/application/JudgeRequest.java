package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.util.List;
import java.util.Objects;

/** O que o worker precisa para avaliar uma submissão (C4 "Submission Loader"). */
public record JudgeRequest(
    ProgrammingLanguage language,
    String sourceCode,
    ResourceLimits limits,
    List<JudgeTestCase> testCases) {

  public JudgeRequest {
    Objects.requireNonNull(language, "language must not be null");
    Objects.requireNonNull(sourceCode, "sourceCode must not be null");
    Objects.requireNonNull(limits, "limits must not be null");
    testCases = List.copyOf(testCases);
    if (testCases.isEmpty()) {
      throw new IllegalArgumentException("A submission is judged against at least one test case");
    }
  }

  /** Sem o código-fonte, que não vai para logs. */
  @Override
  public String toString() {
    return "JudgeRequest[language=%s, limits=%s, testCases=%d]"
        .formatted(language, limits, testCases.size());
  }
}
