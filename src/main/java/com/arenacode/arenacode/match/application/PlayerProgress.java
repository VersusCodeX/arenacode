package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.application.MatchStandingsQuery.SubmissionSummary;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Placar agregado de um jogador (RF12.3, issue #41): o que oponente e espectadores podem ver, sem
 * código-fonte nem dados de casos de teste.
 *
 * <p>{@code testsPassed} e {@code bestPassedAt} vêm do mesmo cálculo da regra de vitória ({@link
 * MatchStandingsQuery#standings}), para o placar nunca divergir do resultado.
 *
 * @param testsPassed maior número de testes aprovados numa submissão
 * @param testsTotal total de testes do problema, conhecido a partir da primeira avaliação; nulo
 *     antes dela
 * @param bestPassedAt {@code submitted_at} da primeira submissão que atingiu {@code testsPassed};
 *     nulo quando {@code testsPassed} é zero
 * @param lastVerdict estado terminal da última submissão avaliada; nulo antes da primeira
 * @param evaluating o jogador tem submissão na fila ou em execução
 * @param submissions submissões do jogador, em ordem de envio
 */
public record PlayerProgress(
    UUID userId,
    int testsPassed,
    Integer testsTotal,
    Instant bestPassedAt,
    String lastVerdict,
    boolean evaluating,
    List<SubmissionSummary> submissions) {

  public PlayerProgress {
    Objects.requireNonNull(userId, "userId must not be null");
    submissions = List.copyOf(submissions);
  }

  /** Placar de cada jogador da partida já iniciada; vazio antes do início. */
  static Map<UUID, PlayerProgress> of(Match match, MatchStandingsQuery standingsQuery) {
    Optional<Instant> cutoff = match.endsAt();
    if (cutoff.isEmpty()) {
      return Map.of();
    }
    Map<UUID, PlayerStanding> standings =
        standingsQuery.standings(match.getId(), cutoff.get()).stream()
            .collect(Collectors.toMap(PlayerStanding::userId, Function.identity()));
    Map<UUID, List<SubmissionSummary>> submissions =
        standingsQuery.submissions(match.getId()).stream()
            .collect(Collectors.groupingBy(SubmissionSummary::userId));
    return match.getPlayers().stream()
        .map(MatchPlayer::getUserId)
        .collect(
            Collectors.toMap(
                Function.identity(),
                userId ->
                    of(
                        standings.getOrDefault(userId, PlayerStanding.none(userId)),
                        submissions.getOrDefault(userId, List.of()))));
  }

  private static PlayerProgress of(PlayerStanding standing, List<SubmissionSummary> submissions) {
    List<SubmissionSummary> ordered =
        submissions.stream().sorted(Comparator.comparing(SubmissionSummary::submittedAt)).toList();
    Optional<SubmissionSummary> lastEvaluated =
        ordered.reversed().stream().filter(submission -> !submission.pending()).findFirst();
    Integer testsTotal =
        ordered.reversed().stream()
            .map(SubmissionSummary::testsTotal)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    return new PlayerProgress(
        standing.userId(),
        standing.bestPassedTests(),
        testsTotal,
        standing.bestPassedAt(),
        lastEvaluated.map(SubmissionSummary::status).orElse(null),
        ordered.stream().anyMatch(SubmissionSummary::pending),
        ordered);
  }
}
