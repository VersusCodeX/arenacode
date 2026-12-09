package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta pública do módulo de partidas para outros módulos: a participação de um usuário numa
 * partida no momento de submeter código (issue #38).
 */
@Service
public class MatchParticipationQuery {

  private final MatchRepository matchRepository;

  public MatchParticipationQuery(MatchRepository matchRepository) {
    this.matchRepository = matchRepository;
  }

  /**
   * Lê a partida com trava compartilhada até o fim da transação do chamador, que é obrigatória.
   * Enquanto a submissão é gravada, a partida não passa a {@code FINISHING}, que exige trava
   * exclusiva; assim, toda submissão aceita aqui conta para o resultado.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<MatchParticipation> lockForSubmission(UUID matchId, UUID userId, Instant now) {
    return matchRepository
        .findByIdForShare(matchId)
        .map(
            match ->
                new MatchParticipation(
                    match.getId(),
                    match.getProblemId(),
                    match.getVisibility() == MatchVisibility.PRIVATE,
                    match.hasPlayer(userId),
                    acceptsSubmissions(match, now)));
  }

  private static boolean acceptsSubmissions(Match match, Instant now) {
    return match.isActive() && !match.isTimeUp(now);
  }

  /**
   * @param privateMatch sala privada: quem não é jogador nem deve saber que ela existe
   * @param player o usuário é jogador da partida
   * @param acceptingSubmissions a partida está {@code ACTIVE} e dentro do tempo
   */
  public record MatchParticipation(
      UUID matchId,
      UUID problemId,
      boolean privateMatch,
      boolean player,
      boolean acceptingSubmissions) {}
}
