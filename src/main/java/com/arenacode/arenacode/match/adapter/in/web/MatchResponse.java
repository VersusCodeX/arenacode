package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerSide;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Estado público de uma sala. {@code problemId} fica nulo até a partida iniciar, para que os dois
 * recebam o problema ao mesmo tempo, quando o tempo começa a correr (RF03.2).
 *
 * <p>Timer (RF12.2): o tempo restante é {@code endsAt - serverTime}; {@code endsAt} é nulo antes do
 * início.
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
    List<PlayerResponse> players) {

  public MatchResponse {
    players = List.copyOf(players);
  }

  static MatchResponse from(Match match, Instant serverTime) {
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
        match.getPlayers().stream().map(PlayerResponse::from).toList());
  }

  /** Jogador da sala. */
  public record PlayerResponse(
      UUID userId, PlayerSide side, boolean ready, MatchPlayerResult result) {

    static PlayerResponse from(MatchPlayer player) {
      return new PlayerResponse(
          player.getUserId(), player.getSide(), player.isReady(), player.getResult());
    }
  }
}
