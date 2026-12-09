package com.arenacode.arenacode.submission.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Resultado da execução de uma submissão contra um caso de teste (RF04.4).
 *
 * <p>Não guarda entrada, saída esperada nem saída do programa: um caso privado não pode vazar por
 * aqui, nem pela saída de um programa que ecoa a entrada.
 *
 * @param executionMs tempo medido no sandbox, incluindo a inicialização da JVM; {@code null} quando
 *     não medido
 * @param memoryKb pico de memória do container de execução; {@code null} quando não medido
 */
public record TestCaseOutcome(
    UUID testCaseId, int ordinal, Verdict verdict, Integer executionMs, Integer memoryKb) {

  public TestCaseOutcome {
    Objects.requireNonNull(testCaseId, "testCaseId must not be null");
    Objects.requireNonNull(verdict, "verdict must not be null");
    if (ordinal < 1) {
      throw new IllegalArgumentException("ordinal must be positive");
    }
    if (verdict == Verdict.COMPILATION_ERROR) {
      throw new IllegalArgumentException("Compilation errors apply to the whole submission");
    }
    if (executionMs != null && executionMs < 0 || memoryKb != null && memoryKb < 0) {
      throw new IllegalArgumentException("Metrics must not be negative");
    }
  }

  public boolean passed() {
    return verdict == Verdict.ACCEPTED;
  }
}
