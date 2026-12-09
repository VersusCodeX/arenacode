package com.arenacode.arenacode.submission.application;

/**
 * Limites do problema para cada caso de teste ({@code problems.time_limit_ms} e {@code
 * problems.memory_limit_kb}). O sandbox acrescenta a folga de inicialização e o consumo próprio do
 * runtime da linguagem.
 */
public record ResourceLimits(int timeLimitMs, int memoryLimitKb) {

  public ResourceLimits {
    if (timeLimitMs <= 0 || memoryLimitKb <= 0) {
      throw new IllegalArgumentException("Limits must be positive");
    }
  }
}
