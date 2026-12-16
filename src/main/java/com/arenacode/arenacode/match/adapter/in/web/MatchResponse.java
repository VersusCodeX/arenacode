package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.application.PlayerProgress;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerSide;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Estado público de uma sala. {@code problemId} fica nulo até a partida iniciar, para que os dois
 * recebam o problema ao mesmo tempo, quando o tempo começa a correr (RF03.2).
 *
 * <p>Timer (RF12.2): o tempo restante é {@code endsAt - serverTime}; {@code endsAt} é nulo antes do
 * início.
 *
 * <p>Reconexão (RF08): {@code lastEventSequence} é a sequência do último evento da partida já
 * refletido neste estado; eventos do WebSocket com sequência menor ou igual podem ser descartados.
 */
public record MatchResponse(
    UUID id,
    MatchVisibility visibility,
    MatchStatus status,
    UUID problemId,
    long durationSeconds,
    Instant createdAt,
    Instant startedAt,
    Instant endsAt,
    Instant finishedAt,
    Instant serverTime,
    long lastEventSequence,
    List<PlayerResponse> players) {

  public MatchResponse {
    players = List.copyOf(players);
  }

  static MatchResponse from(Match match, Instant serverTime) {
    return from(match, serverTime, Map.of());
  }

  /**
   * @param progress placar agregado de cada jogador; vazio antes do início
   */
  static MatchResponse from(Match match, Instant serverTime, Map<UUID, PlayerProgress> progress) {
    // O problema só aparece depois do início, para nenhum jogador lê-lo antes de o tempo correr.
    boolean problemRevealed = match.getStartedAt() != null;
    return new MatchResponse(
        match.getId(),
        match.getVisibility(),
        match.getStatus(),
        problemRevealed ? match.getProblemId() : null,
        match.getDuration().toSeconds(),
        match.getCreatedAt(),
        match.getStartedAt(),
        match.endsAt().orElse(null),
        match.getFinishedAt(),
        serverTime,
        match.getLastEventSequence(),
        match.getPlayers().stream()
            .map(
                player ->
                    PlayerResponse.from(
                        player,
                        problemRevealed
                            ? progress.getOrDefault(player.getUserId(), notStarted(player))
                            : null))
            .toList());
  }

  private static PlayerProgress notStarted(MatchPlayer player) {
    return new PlayerProgress(player.getUserId(), 0, null, null, null, false, List.of());
  }

  /**
   * Jogador da sala, com o placar agregado (RF12.3): nada de código-fonte nem dados de casos de
   * teste. Os campos do placar são nulos antes do início.
   *
   * @param testsPassed melhor número de testes aprovados numa submissão
   * @param testsTotal total de testes do problema; nulo até a primeira avaliação
   * @param bestPassedAt envio da primeira submissão que atingiu {@code testsPassed}; nulo enquanto
   *     nenhum teste passou
   * @param lastVerdict veredito da última submissão avaliada
   * @param evaluating nulo antes do início; {@code true} com submissão na fila ou em execução
   */
  public record PlayerResponse(
      UUID userId,
      PlayerSide side,
      boolean ready,
      MatchPlayerResult result,
      Integer testsPassed,
      Integer testsTotal,
      Instant bestPassedAt,
      String lastVerdict,
      Boolean evaluating) {

    static PlayerResponse from(MatchPlayer player, PlayerProgress progress) {
      return new PlayerResponse(
          player.getUserId(),
          player.getSide(),
          player.isReady(),
          player.getResult(),
          progress == null ? null : progress.testsPassed(),
          progress == null ? null : progress.testsTotal(),
          progress == null ? null : progress.bestPassedAt(),
          progress == null ? null : progress.lastVerdict(),
          progress == null ? null : progress.evaluating());
    }
  }
}
