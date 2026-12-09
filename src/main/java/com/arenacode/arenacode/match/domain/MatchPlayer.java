package com.arenacode.arenacode.match.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Participação de um usuário numa partida. Alterada somente pela raiz do agregado {@link Match}.
 */
public final class MatchPlayer {

  private final UUID userId;
  private final PlayerSide side;
  private final Integer ratingBefore;
  private final Integer ratingAfter;
  private final Instant joinedAt;
  private MatchPlayerResult result;

  MatchPlayer(UUID userId, PlayerSide side, Integer ratingBefore, Instant joinedAt) {
    this(userId, side, ratingBefore, null, MatchPlayerResult.PENDING, joinedAt);
  }

  private MatchPlayer(
      UUID userId,
      PlayerSide side,
      Integer ratingBefore,
      Integer ratingAfter,
      MatchPlayerResult result,
      Instant joinedAt) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.side = Objects.requireNonNull(side, "side must not be null");
    this.ratingBefore = requireNonNegative(ratingBefore, "ratingBefore");
    this.ratingAfter = requireNonNegative(ratingAfter, "ratingAfter");
    this.result = Objects.requireNonNull(result, "result must not be null");
    this.joinedAt = Objects.requireNonNull(joinedAt, "joinedAt must not be null");
  }

  /** Reconstitui um jogador já persistido. Uso restrito a adapters de persistência. */
  public static MatchPlayer restore(
      UUID userId,
      PlayerSide side,
      Integer ratingBefore,
      Integer ratingAfter,
      MatchPlayerResult result,
      Instant joinedAt) {
    return new MatchPlayer(userId, side, ratingBefore, ratingAfter, result, joinedAt);
  }

  void assignResult(MatchPlayerResult result) {
    this.result = Objects.requireNonNull(result, "result must not be null");
  }

  private static Integer requireNonNegative(Integer value, String name) {
    if (value != null && value < 0) {
      throw new IllegalArgumentException(name + " must not be negative");
    }
    return value;
  }

  public UUID getUserId() {
    return userId;
  }

  public PlayerSide getSide() {
    return side;
  }

  public Integer getRatingBefore() {
    return ratingBefore;
  }

  public Integer getRatingAfter() {
    return ratingAfter;
  }

  public MatchPlayerResult getResult() {
    return result;
  }

  public Instant getJoinedAt() {
    return joinedAt;
  }
}
