package com.arenacode.arenacode.match.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Evento da partida (RF08). A sequência é monotônica por partida e começa em 1, para o cliente
 * detectar lacunas depois de reconectar.
 *
 * @param actorUserId jogador que causou o evento; {@code null} quando foi o sistema (início, fim,
 *     expiração)
 */
public record MatchEvent(
    UUID matchId, long sequence, UUID actorUserId, Instant occurredAt, MatchEventPayload payload) {

  public MatchEvent {
    Objects.requireNonNull(matchId, "matchId must not be null");
    Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    Objects.requireNonNull(payload, "payload must not be null");
    if (sequence < 1) {
      throw new IllegalArgumentException("sequence must be positive");
    }
  }

  public MatchEventType type() {
    return payload.type();
  }
}
