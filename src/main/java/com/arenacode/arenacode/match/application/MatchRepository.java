package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import java.util.Optional;
import java.util.UUID;

/** Port de saída para persistência de partidas. */
public interface MatchRepository {

  /**
   * Persiste a partida e seus jogadores e devolve o estado gravado, com a nova versão.
   *
   * <p>Falha com {@code DataIntegrityViolationException} quando um jogador já está em outra partida
   * em andamento, e com {@code OptimisticLockingFailureException} quando a partida foi alterada por
   * outra transação.
   */
  Match save(Match match);

  Optional<Match> findById(UUID id);

  /** Indica se o usuário já é jogador de alguma partida em andamento (status não terminal). */
  boolean isUserInMatchInProgress(UUID userId);
}
