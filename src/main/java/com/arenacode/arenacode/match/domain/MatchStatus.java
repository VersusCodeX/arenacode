package com.arenacode.arenacode.match.domain;

/**
 * Estados de uma partida (RF03) e as transições permitidas entre eles.
 *
 * <pre>
 * WAITING_FOR_PLAYERS -> READY -> ACTIVE -> FINISHING -> FINISHED
 * WAITING_FOR_PLAYERS | READY -> CANCELLED | EXPIRED
 * ACTIVE -> CANCELLED
 * </pre>
 *
 * <p>{@code EXPIRED} é reservado à sala que não chega a iniciar; uma partida iniciada que atinge o
 * tempo limite passa por {@code FINISHING} e termina em {@code FINISHED}.
 */
public enum MatchStatus {
  WAITING_FOR_PLAYERS,
  READY,
  ACTIVE,
  FINISHING,
  FINISHED,
  CANCELLED,
  EXPIRED;

  public boolean canTransitionTo(MatchStatus target) {
    return switch (this) {
      case WAITING_FOR_PLAYERS -> target == READY || target == CANCELLED || target == EXPIRED;
      case READY -> target == ACTIVE || target == CANCELLED || target == EXPIRED;
      case ACTIVE -> target == FINISHING || target == CANCELLED;
      case FINISHING -> target == FINISHED;
      case FINISHED, CANCELLED, EXPIRED -> false;
    };
  }

  public boolean isTerminal() {
    return this == FINISHED || this == CANCELLED || this == EXPIRED;
  }
}
