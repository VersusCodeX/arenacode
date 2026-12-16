package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.platform.exception.ConflictException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resultado final da partida, base da tela de resultado (RF12.3, issue #41): vencedor ou empate e o
 * desempenho de cada jogador, com os vereditos das submissões. Nunca inclui código-fonte nem dados
 * de casos de teste.
 *
 * <p>Quem pode ver é a mesma regra do {@code GET /api/v1/matches/{id}}.
 */
@Service
public class MatchResultService {

  private final MatchRoomService roomService;
  private final MatchStandingsQuery standingsQuery;

  public MatchResultService(MatchRoomService roomService, MatchStandingsQuery standingsQuery) {
    this.roomService = roomService;
    this.standingsQuery = standingsQuery;
  }

  /** Resultado da partida {@code FINISHED}; em qualquer outro estado, {@link ConflictException}. */
  @Transactional(readOnly = true)
  public MatchResult result(UUID matchId, UUID userId) {
    Match match = roomService.getRoom(matchId, userId);
    if (match.getStatus() != MatchStatus.FINISHED) {
      throw new ConflictException("Match has not finished");
    }
    return new MatchResult(match, PlayerProgress.of(match, standingsQuery));
  }

  /**
   * @param progress desempenho de cada jogador
   */
  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP",
      justification =
          "Transporta o agregado do caso de uso ao adapter web, que só o lê para montar a"
              + " resposta; copiar o agregado não protegeria nenhuma invariante.")
  public record MatchResult(Match match, Map<UUID, PlayerProgress> progress) {
    public MatchResult {
      Objects.requireNonNull(match, "match must not be null");
      progress = Map.copyOf(progress);
    }
  }
}
