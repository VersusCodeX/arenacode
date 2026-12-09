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
 * Estado público de uma sala. {@code problemId} fica nulo enquanto a sala aguarda jogadores, para
 * que os dois recebam o problema ao mesmo tempo (RF03.2).
 */
public record MatchResponse(
    UUID id,
    MatchVisibility visibility,
    MatchStatus status,
    UUID problemId,
    long durationSeconds,
    Instant createdAt,
    Instant startedAt,
    Instant finishedAt,
    List<PlayerResponse> players) {

  public MatchResponse {
    players = List.copyOf(players);
  }

  static MatchResponse from(Match match) {
    boolean problemRevealed = match.getStatus() != MatchStatus.WAITING_FOR_PLAYERS;
    return new MatchResponse(
        match.getId(),
        match.getVisibility(),
        match.getStatus(),
        problemRevealed ? match.getProblemId() : null,
        match.getDuration().toSeconds(),
        match.getCreatedAt(),
        match.getStartedAt(),
        match.getFinishedAt(),
        match.getPlayers().stream().map(PlayerResponse::from).toList());
  }

  /** Jogador da sala. */
  public record PlayerResponse(UUID userId, PlayerSide side, MatchPlayerResult result) {

    static PlayerResponse from(MatchPlayer player) {
      return new PlayerResponse(player.getUserId(), player.getSide(), player.getResult());
    }
  }
}
