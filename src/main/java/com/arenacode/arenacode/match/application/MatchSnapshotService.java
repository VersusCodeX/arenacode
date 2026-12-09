package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Snapshot da partida para reconexão e regra de quem pode acompanhá-la em tempo real (RF08).
 *
 * <p>A regra é a mesma do {@code GET /api/v1/matches/{id}}: sala privada só para os jogadores; sala
 * pública para qualquer usuário autenticado, como espectador.
 */
@Service
public class MatchSnapshotService {

  private final MatchRoomService roomService;
  private final MatchRepository matchRepository;
  private final MatchStandingsQuery standingsQuery;

  public MatchSnapshotService(
      MatchRoomService roomService,
      MatchRepository matchRepository,
      MatchStandingsQuery standingsQuery) {
    this.roomService = roomService;
    this.matchRepository = matchRepository;
    this.standingsQuery = standingsQuery;
  }

  /**
   * Estado atual com o placar agregado: melhor número de testes aprovados de cada jogador, depois
   * do início. O cliente compara a sua última sequência recebida com {@code lastEventSequence}.
   */
  @Transactional(readOnly = true)
  public MatchSnapshot snapshot(UUID matchId, UUID userId) {
    Match match = roomService.getRoom(matchId, userId);
    if (match.endsAt().isEmpty()) {
      return new MatchSnapshot(match, Map.of());
    }
    Map<UUID, Integer> testsPassed =
        standingsQuery.standings(matchId, match.endsAt().get()).stream()
            .collect(Collectors.toMap(PlayerStanding::userId, PlayerStanding::bestPassedTests));
    return new MatchSnapshot(match, testsPassed);
  }

  /** Indica se o usuário pode assinar os eventos da partida. */
  @Transactional(readOnly = true)
  public boolean canWatch(UUID matchId, UUID userId) {
    return matchRepository
        .findById(matchId)
        .filter(match -> match.getVisibility() == MatchVisibility.PUBLIC || match.hasPlayer(userId))
        .isPresent();
  }

  /**
   * @param testsPassed melhor número de testes aprovados de cada jogador; vazio antes do início
   */
  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP",
      justification =
          "Transporta o agregado do caso de uso ao adapter web, que só o lê para montar a"
              + " resposta; copiar o agregado não protegeria nenhuma invariante.")
  public record MatchSnapshot(Match match, Map<UUID, Integer> testsPassed) {
    public MatchSnapshot {
      Objects.requireNonNull(match, "match must not be null");
      testsPassed = Map.copyOf(testsPassed);
    }
  }
}
