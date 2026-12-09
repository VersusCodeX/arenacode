package com.arenacode.arenacode.match.domain;

/** Lançada quando uma operação exigiria uma transição de estado não permitida para a partida. */
public class InvalidMatchStateTransitionException extends IllegalStateException {

  private static final long serialVersionUID = 1L;

  private final MatchStatus from;
  private final MatchStatus to;

  public InvalidMatchStateTransitionException(MatchStatus from, MatchStatus to) {
    super("Match cannot transition from " + from + " to " + to);
    this.from = from;
    this.to = to;
  }

  public MatchStatus getFrom() {
    return from;
  }

  public MatchStatus getTo() {
    return to;
  }
}
