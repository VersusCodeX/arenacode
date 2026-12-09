package com.arenacode.arenacode.submission.domain;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Resultado agregado da execução de uma submissão contra os casos de teste do problema.
 *
 * @param executionMs tempo de execução; {@code null} quando não houve execução (por exemplo, erro
 *     de compilação)
 * @param memoryKb memória usada; {@code null} quando não houve execução
 */
public record ExecutionResult(
    Verdict verdict, int testsTotal, int testsPassed, Integer executionMs, Integer memoryKb) {

  public ExecutionResult {
    Objects.requireNonNull(verdict, "verdict must not be null");
    if (testsTotal < 0 || testsPassed < 0 || testsPassed > testsTotal) {
      throw new IllegalArgumentException("testsPassed must be between 0 and testsTotal");
    }
    if (verdict == Verdict.ACCEPTED && (testsTotal == 0 || testsPassed != testsTotal)) {
      throw new IllegalArgumentException("An accepted result passes every test");
    }
    if (executionMs != null && executionMs < 0 || memoryKb != null && memoryKb < 0) {
      throw new IllegalArgumentException("Metrics must not be negative");
    }
  }

  /**
   * Agrega os resultados por caso de teste (todos os casos rodam, RF04.3). O veredicto é o do
   * primeiro caso que falhou, pela ordem, ou {@code ACCEPTED}; tempo e memória são os maiores
   * medidos.
   */
  public static ExecutionResult of(List<TestCaseOutcome> outcomes) {
    if (outcomes.isEmpty()) {
      throw new IllegalArgumentException("A result needs at least one test case");
    }
    List<TestCaseOutcome> ordered =
        outcomes.stream().sorted(Comparator.comparingInt(TestCaseOutcome::ordinal)).toList();
    Verdict verdict =
        ordered.stream()
            .filter(outcome -> !outcome.passed())
            .map(TestCaseOutcome::verdict)
            .findFirst()
            .orElse(Verdict.ACCEPTED);
    int passed = (int) ordered.stream().filter(TestCaseOutcome::passed).count();
    return new ExecutionResult(
        verdict,
        ordered.size(),
        passed,
        max(ordered.stream().map(TestCaseOutcome::executionMs).toList()),
        max(ordered.stream().map(TestCaseOutcome::memoryKb).toList()));
  }

  /** Erro de compilação: nenhum caso roda. */
  public static ExecutionResult compilationError(int testsTotal) {
    return new ExecutionResult(Verdict.COMPILATION_ERROR, testsTotal, 0, null, null);
  }

  private static Integer max(List<Integer> values) {
    return values.stream().filter(Objects::nonNull).max(Integer::compare).orElse(null);
  }
}
