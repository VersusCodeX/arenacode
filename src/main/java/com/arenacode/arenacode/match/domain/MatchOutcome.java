package com.arenacode.arenacode.match.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Resultado de uma partida: vencedor ou empate. {@link #decide} aplica a regra de vitória de
 * requirements.md (RF03, "Duração e regra de vitória"):
 *
 * <ol>
 *   <li>se algum jogador teve submissão {@code ACCEPTED}, vence o de menor {@code submitted_at};
 *   <li>senão, vence quem aprovou mais testes na sua melhor submissão;
 *   <li>com o mesmo número de testes, vence quem atingiu essa contagem primeiro;
 *   <li>sem teste aprovado de nenhum lado, empate.
 * </ol>
 *
 * <p>{@code submitted_at} idêntico num critério de desempate resulta em empate.
 */
public final class MatchOutcome {

  private static final MatchOutcome DRAW = new MatchOutcome(null);

  private final UUID winnerUserId;

  private MatchOutcome(UUID winnerUserId) {
    this.winnerUserId = winnerUserId;
  }

  public static MatchOutcome winner(UUID userId) {
    return new MatchOutcome(Objects.requireNonNull(userId, "userId must not be null"));
  }

  public static MatchOutcome draw() {
    return DRAW;
  }

  /** Decide o resultado entre os dois jogadores a partir do desempenho de cada um. */
  public static MatchOutcome decide(PlayerStanding first, PlayerStanding second) {
    Objects.requireNonNull(first, "first must not be null");
    Objects.requireNonNull(second, "second must not be null");
    if (first.userId().equals(second.userId())) {
      throw new IllegalArgumentException("Standings must belong to distinct players");
    }

    if (first.hasAccepted() || second.hasAccepted()) {
      return earliest(first, first.firstAcceptedAt(), second, second.firstAcceptedAt());
    }
    if (first.bestPassedTests() != second.bestPassedTests()) {
      return winner(
          first.bestPassedTests() > second.bestPassedTests() ? first.userId() : second.userId());
    }
    if (first.bestPassedTests() == 0) {
      return draw();
    }
    return earliest(first, first.bestPassedAt(), second, second.bestPassedAt());
  }

  /** Vence quem tem o menor horário; horário ausente perde; horários iguais empatam. */
  private static MatchOutcome earliest(
      PlayerStanding first, Instant firstAt, PlayerStanding second, Instant secondAt) {
    if (secondAt == null) {
      return winner(first.userId());
    }
    if (firstAt == null) {
      return winner(second.userId());
    }
    int comparison = firstAt.compareTo(secondAt);
    if (comparison == 0) {
      return draw();
    }
    return winner(comparison < 0 ? first.userId() : second.userId());
  }

  public boolean isDraw() {
    return winnerUserId == null;
  }

  public Optional<UUID> winnerUserId() {
    return Optional.ofNullable(winnerUserId);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof MatchOutcome outcome
        && Objects.equals(winnerUserId, outcome.winnerUserId);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(winnerUserId);
  }

  @Override
  public String toString() {
    return isDraw() ? "MatchOutcome[draw]" : "MatchOutcome[winner=" + winnerUserId + "]";
  }
}
