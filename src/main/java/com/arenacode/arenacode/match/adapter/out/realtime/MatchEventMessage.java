package com.arenacode.arenacode.match.adapter.out.realtime;

import com.arenacode.arenacode.match.domain.MatchEvent;
import com.arenacode.arenacode.match.domain.MatchEventPayload;
import com.arenacode.arenacode.match.domain.MatchEventType;
import java.time.Instant;
import java.util.UUID;

/**
 * Mensagem entregue em {@code /topic/matches/{matchId}} (RF08). Nunca contém código-fonte nem dados
 * de casos de teste.
 */
public record MatchEventMessage(
    UUID matchId,
    long sequence,
    MatchEventType type,
    Instant occurredAt,
    MatchEventPayload payload) {

  static MatchEventMessage from(MatchEvent event) {
    return new MatchEventMessage(
        event.matchId(), event.sequence(), event.type(), event.occurredAt(), event.payload());
  }
}
