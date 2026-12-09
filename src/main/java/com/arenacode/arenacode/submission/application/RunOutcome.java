package com.arenacode.arenacode.submission.application;

import java.util.Objects;

/**
 * Resultado de uma execução no sandbox.
 *
 * @param exitCode código de saída do programa; só tem sentido quando {@code COMPLETED}
 * @param stdout saída do programa; vazia quando o status não é {@code COMPLETED}
 * @param executionMs tempo medido; {@code null} quando não medido
 * @param memoryKb pico de memória; {@code null} quando não medido
 */
public record RunOutcome(
    Status status, int exitCode, String stdout, Integer executionMs, Integer memoryKb) {

  public enum Status {
    COMPLETED,
    TIME_LIMIT_EXCEEDED,
    MEMORY_LIMIT_EXCEEDED,
    OUTPUT_LIMIT_EXCEEDED
  }

  public RunOutcome {
    Objects.requireNonNull(status, "status must not be null");
    Objects.requireNonNull(stdout, "stdout must not be null");
  }

  public static RunOutcome completed(
      int exitCode, String stdout, Integer executionMs, Integer memoryKb) {
    return new RunOutcome(Status.COMPLETED, exitCode, stdout, executionMs, memoryKb);
  }

  public static RunOutcome stopped(Status status, Integer executionMs, Integer memoryKb) {
    if (status == Status.COMPLETED) {
      throw new IllegalArgumentException("Use completed() for a finished run");
    }
    return new RunOutcome(status, -1, "", executionMs, memoryKb);
  }

  /** Evita que a saída do programa (que pode ecoar a entrada de um caso privado) vá para logs. */
  @Override
  public String toString() {
    return "RunOutcome[status=%s, exitCode=%d, stdoutLength=%d, executionMs=%s, memoryKb=%s]"
        .formatted(status, exitCode, stdout.length(), executionMs, memoryKb);
  }
}
