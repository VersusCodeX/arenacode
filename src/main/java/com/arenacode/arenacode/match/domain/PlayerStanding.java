package com.arenacode.arenacode.match.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Desempenho de um jogador nas submissões que contam para a partida, isto é, recebidas enquanto ela
 * estava {@code ACTIVE}. Entrada da regra de vitória ({@link MatchOutcome#decide}).
 *
 * <p>Submissões em {@code SYSTEM_ERROR} contam como zero testes aprovados (requirements.md, RF03).
 *
 * @param firstAcceptedAt {@code submitted_at} da primeira submissão {@code ACCEPTED}; {@code null}
 *     se não houve nenhuma
 * @param bestPassedTests maior número de testes aprovados numa única submissão
 * @param bestPassedAt menor {@code submitted_at} entre as submissões que atingiram {@code
 *     bestPassedTests}; {@code null} quando {@code bestPassedTests} é zero
 */
public record PlayerStanding(
    UUID userId, Instant firstAcceptedAt, int bestPassedTests, Instant bestPassedAt) {

  public PlayerStanding {
    Objects.requireNonNull(userId, "userId must not be null");
    if (bestPassedTests < 0) {
      throw new IllegalArgumentException("bestPassedTests must not be negative");
    }
    if ((bestPassedTests > 0) != (bestPassedAt != null)) {
      throw new IllegalArgumentException(
          "bestPassedAt is required when, and only when, bestPassedTests is positive");
    }
  }

  /** Jogador sem nenhuma submissão que conte. */
  public static PlayerStanding none(UUID userId) {
    return new PlayerStanding(userId, null, 0, null);
  }

  boolean hasAccepted() {
    return firstAcceptedAt != null;
  }
}
