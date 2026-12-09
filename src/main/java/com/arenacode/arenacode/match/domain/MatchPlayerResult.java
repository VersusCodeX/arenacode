package com.arenacode.arenacode.match.domain;

/** Resultado de um jogador numa partida; {@code PENDING} enquanto a partida não termina. */
public enum MatchPlayerResult {
  PENDING,
  WIN,
  LOSS,
  DRAW,
  FORFEIT,
  DISCONNECTED
}
