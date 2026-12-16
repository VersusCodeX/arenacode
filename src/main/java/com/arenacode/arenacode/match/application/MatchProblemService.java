package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.application.ProblemStatementSource.MatchProblem;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.platform.exception.ConflictException;
import com.arenacode.arenacode.platform.exception.ResourceNotFoundException;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enunciado do problema da partida (RF03.2, issue #59): os dois jogadores o recebem ao mesmo tempo,
 * só a partir do início, e ele continua disponível depois do fim, para a tela de resultado.
 *
 * <p>Quem pode ver é a mesma regra do {@code GET /api/v1/matches/{id}}. Não existe catálogo público
 * de problemas: com poucos problemas, os jogadores poderiam estudá-los antes da partida.
 */
@Service
public class MatchProblemService {

  /** Estados de partida que já iniciou; {@code CANCELLED} e {@code EXPIRED} nunca iniciaram. */
  private static final Set<MatchStatus> STARTED =
      EnumSet.of(MatchStatus.ACTIVE, MatchStatus.FINISHING, MatchStatus.FINISHED);

  private final MatchRoomService roomService;
  private final ProblemStatementSource statementSource;

  public MatchProblemService(MatchRoomService roomService, ProblemStatementSource statementSource) {
    this.roomService = roomService;
    this.statementSource = statementSource;
  }

  /** Enunciado da partida já iniciada; antes disso, {@link ConflictException}. */
  @Transactional(readOnly = true)
  public MatchProblem problem(UUID matchId, UUID userId) {
    Match match = roomService.getRoom(matchId, userId);
    if (!STARTED.contains(match.getStatus())) {
      throw new ConflictException("Match has not started");
    }
    return statementSource
        .statementOf(match.getProblemId())
        .orElseThrow(
            () -> new ResourceNotFoundException("Problem", match.getProblemId().toString()));
  }
}
