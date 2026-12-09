package com.arenacode.arenacode.submission.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Port de saída para o módulo de partidas: a partida pode receber submissão deste usuário? */
public interface MatchGate {

  /**
   * Trava a partida em modo compartilhado até o fim da transação corrente, que é obrigatória, e
   * descreve a participação do usuário. Vazio quando a partida não existe.
   */
  Optional<MatchAccess> lockForSubmission(UUID matchId, UUID userId, Instant now);

  /**
   * @param privateMatch sala privada: para quem não é jogador, a partida "não existe"
   * @param player o usuário é jogador da partida
   * @param acceptingSubmissions a partida está ativa e dentro do tempo
   */
  record MatchAccess(
      UUID problemId, boolean privateMatch, boolean player, boolean acceptingSubmissions) {}
}
