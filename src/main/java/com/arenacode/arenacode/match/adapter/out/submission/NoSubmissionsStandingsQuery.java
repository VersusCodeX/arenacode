package com.arenacode.arenacode.match.adapter.out.submission;

import com.arenacode.arenacode.match.application.MatchStandingsQuery;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementação provisória de {@link MatchStandingsQuery} enquanto o módulo de submissões não
 * existe: nenhuma partida tem submissões, então o fim do tempo termina em empate.
 *
 * <p>Substituída pela implementação sobre a tabela de submissões na issue #38.
 */
@Component
class NoSubmissionsStandingsQuery implements MatchStandingsQuery {

  @Override
  public boolean hasPendingSubmissions(UUID matchId) {
    return false;
  }

  @Override
  public List<PlayerStanding> standings(UUID matchId, Instant cutoff) {
    return List.of();
  }
}
