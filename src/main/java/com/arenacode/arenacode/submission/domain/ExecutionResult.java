package com.arenacode.arenacode.submission.domain;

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
}
