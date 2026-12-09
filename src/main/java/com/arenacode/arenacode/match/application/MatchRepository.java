package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import java.time.Instant;
import java.util.List;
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

  /**
   * Carrega a partida com trava de escrita na linha até o fim da transação corrente, que é
   * obrigatória. Serializa as decisões de ciclo de vida da mesma partida (ADR 0006).
   */
  Optional<Match> findByIdForUpdate(UUID id);

  /**
   * Carrega a partida com trava compartilhada na linha até o fim da transação corrente, que é
   * obrigatória: impede mudanças na partida, mas não bloqueia outras leituras compartilhadas.
   */
  Optional<Match> findByIdForShare(UUID id);

  /** Partidas {@code ACTIVE}, para a reconciliação de soluções aceitas. */
  List<UUID> findActiveIds(int limit);

  /** Salas não iniciadas que passaram do prazo: aguardando oponente ou aguardando "pronto". */
  List<UUID> findIdsToExpire(Instant waitingCreatedBefore, Instant fullBefore, int limit);

  /** Partidas {@code ACTIVE} cujo tempo acabou até {@code now}. */
  List<UUID> findActiveIdsEndedBy(Instant now, int limit);

  /** Partidas em {@code FINISHING}, aguardando o resultado final. */
  List<UUID> findFinishingIds(int limit);

  /** Indica se o usuário já é jogador de alguma partida em andamento (status não terminal). */
  boolean isUserInMatchInProgress(UUID userId);
}
