package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.application.MatchResultService.MatchResult;
import com.arenacode.arenacode.match.application.MatchStandingsQuery.SubmissionSummary;
import com.arenacode.arenacode.match.application.PlayerProgress;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.PlayerSide;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Resultado final da partida, base da tela de resultado (RF12.3). Sem código-fonte, saída do
 * compilador nem dados de casos de teste.
 *
 * @param winnerUserId nulo no empate
 */
public record MatchResultResponse(
    UUID matchId,
    UUID problemId,
    Instant startedAt,
    Instant finishedAt,
    UUID winnerUserId,
    boolean draw,
    List<PlayerResultResponse> players) {

  public MatchResultResponse {
    players = List.copyOf(players);
  }

  /**
   * @param names nome de exibição de cada jogador; quem não estiver no mapa fica sem nome
   */
  static MatchResultResponse from(MatchResult result, Map<UUID, String> names) {
    Match match = result.match();
    UUID winner =
        match.getPlayers().stream()
            .filter(player -> player.getResult() == MatchPlayerResult.WIN)
            .map(MatchPlayer::getUserId)
            .findFirst()
            .orElse(null);
    return new MatchResultResponse(
        match.getId(),
        match.getProblemId(),
        match.getStartedAt(),
        match.getFinishedAt(),
        winner,
        winner == null,
        match.getPlayers().stream()
            .map(
                player ->
                    PlayerResultResponse.from(
                        player,
                        names.get(player.getUserId()),
                        result.progress().get(player.getUserId()),
                        match.getStartedAt()))
            .toList());
  }

  /**
   * Desempenho de um jogador.
   *
   * @param displayName nome de exibição do jogador (issue #78); nulo se o usuário não existe mais
   * @param testsPassed maior número de testes aprovados numa submissão
   * @param testsTotal total de testes do problema; nulo se o jogador não teve submissão avaliada
   * @param timeMillis do início da partida ao envio da submissão que atingiu {@code testsPassed};
   *     para quem resolveu, é o tempo de solução. Nulo quando nenhum teste passou
   */
  public record PlayerResultResponse(
      UUID userId,
      String displayName,
      PlayerSide side,
      MatchPlayerResult result,
      int testsPassed,
      Integer testsTotal,
      Long timeMillis,
      List<SubmissionResultResponse> submissions) {

    public PlayerResultResponse {
      submissions = List.copyOf(submissions);
    }

    static PlayerResultResponse from(
        MatchPlayer player, String displayName, PlayerProgress progress, Instant startedAt) {
      return new PlayerResultResponse(
          player.getUserId(),
          displayName,
          player.getSide(),
          player.getResult(),
          progress.testsPassed(),
          progress.testsTotal(),
          progress.bestPassedAt() == null
              ? null
              : Duration.between(startedAt, progress.bestPassedAt()).toMillis(),
          progress.submissions().stream()
              .map(submission -> SubmissionResultResponse.from(submission, startedAt))
              .toList());
    }
  }

  /**
   * Uma submissão do jogador.
   *
   * @param status veredito, ou {@code SYSTEM_ERROR}/{@code CANCELLED}
   * @param elapsedMillis do início da partida ao envio
   * @param testsPassed nulo sem resultado ({@code SYSTEM_ERROR}, {@code CANCELLED})
   * @param testsTotal nulo sem resultado ({@code SYSTEM_ERROR}, {@code CANCELLED})
   */
  public record SubmissionResultResponse(
      String status,
      Instant submittedAt,
      long elapsedMillis,
      Integer testsPassed,
      Integer testsTotal) {

    static SubmissionResultResponse from(SubmissionSummary submission, Instant startedAt) {
      return new SubmissionResultResponse(
          submission.status(),
          submission.submittedAt(),
          Duration.between(startedAt, submission.submittedAt()).toMillis(),
          submission.testsPassed(),
          submission.testsTotal());
    }
  }
}
