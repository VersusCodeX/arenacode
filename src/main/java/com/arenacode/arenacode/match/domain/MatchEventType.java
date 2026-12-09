package com.arenacode.arenacode.match.domain;

/**
 * Tipos de evento da partida entregues em tempo real (RF08.1) e gravados em {@code match_events}.
 * Fase 1 (issue #37); os demais tipos do diagrama de classes entram com as fases seguintes.
 */
public enum MatchEventType {
  PLAYER_JOINED,
  PLAYER_READY,
  MATCH_STARTED,
  SUBMISSION_EVALUATED,
  MATCH_FINISHED,
  MATCH_EXPIRED
}
