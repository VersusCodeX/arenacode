package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.MatchEvent;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Eventos gravados junto com a partida, publicados dentro da transação como evento do Spring. Quem
 * entrega aos clientes só age depois do commit, para nunca anunciar uma mudança desfeita.
 */
public record MatchEventsRecorded(UUID matchId, List<MatchEvent> events) {

  public MatchEventsRecorded {
    Objects.requireNonNull(matchId, "matchId must not be null");
    events = List.copyOf(events);
  }
}
