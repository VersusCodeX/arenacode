package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.PlayerStanding;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Port de saída para o desempenho dos jogadores nas submissões de uma partida. Implementado pelo
 * módulo de submissões, que depende do de partidas, e não o contrário.
 */
public interface MatchStandingsQuery {

  /** Indica se a partida ainda tem submissão sem resultado terminal (na fila ou em execução). */
  boolean hasPendingSubmissions(UUID matchId);

  /** Indica se algum jogador já teve submissão {@code ACCEPTED} na partida. */
  boolean hasAcceptedSubmission(UUID matchId);

  /**
   * Desempenho de cada jogador considerando só as submissões recebidas antes de {@code cutoff}.
   * Jogador sem submissão pode ficar de fora da lista; {@code SYSTEM_ERROR} conta como zero testes
   * aprovados.
   */
  List<PlayerStanding> standings(UUID matchId, Instant cutoff);

  /**
   * Todas as submissões da partida, em ordem de envio, sem código-fonte nem dados de casos de teste
   * (placar e resultado, issue #41).
   */
  List<SubmissionSummary> submissions(UUID matchId);

  /**
   * Resumo de uma submissão.
   *
   * @param status estado da submissão, como texto: o veredito, quando terminal
   * @param pending ainda sem estado terminal (na fila ou em execução)
   * @param testsPassed nulo enquanto não há resultado e em {@code SYSTEM_ERROR}
   * @param testsTotal nulo enquanto não há resultado e em {@code SYSTEM_ERROR}
   */
  record SubmissionSummary(
      UUID userId,
      String status,
      boolean pending,
      Integer testsPassed,
      Integer testsTotal,
      Instant submittedAt) {

    public SubmissionSummary {
      Objects.requireNonNull(userId, "userId must not be null");
      Objects.requireNonNull(status, "status must not be null");
      Objects.requireNonNull(submittedAt, "submittedAt must not be null");
    }
  }
}
