package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import java.util.List;
import java.util.Objects;

/**
 * Avaliação completa de uma submissão.
 *
 * @param testCases resultado de cada caso, pela ordem; vazio quando a compilação falhou
 * @param compilerOutput saída do compilador, truncada
 */
public record Judgement(
    ExecutionResult result, List<TestCaseOutcome> testCases, String compilerOutput) {

  public Judgement {
    Objects.requireNonNull(result, "result must not be null");
    Objects.requireNonNull(compilerOutput, "compilerOutput must not be null");
    testCases = List.copyOf(testCases);
  }
}
