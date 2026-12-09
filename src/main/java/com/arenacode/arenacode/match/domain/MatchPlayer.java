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
  private Instant readyAt;

  MatchPlayer(UUID userId, PlayerSide side, Integer ratingBefore, Instant joinedAt) {
    this(userId, side, ratingBefore, null, MatchPlayerResult.PENDING, joinedAt, null);
  }

  private MatchPlayer(
      UUID userId,
      PlayerSide side,
      Integer ratingBefore,
      Integer ratingAfter,
      MatchPlayerResult result,
      Instant joinedAt,
      Instant readyAt) {
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.side = Objects.requireNonNull(side, "side must not be null");
    this.ratingBefore = requireNonNegative(ratingBefore, "ratingBefore");
    this.ratingAfter = requireNonNegative(ratingAfter, "ratingAfter");
    this.result = Objects.requireNonNull(result, "result must not be null");
    this.joinedAt = Objects.requireNonNull(joinedAt, "joinedAt must not be null");
    this.readyAt = readyAt;
  }

  /** Reconstitui um jogador já persistido. Uso restrito a adapters de persistência. */
  public static MatchPlayer restore(
      UUID userId,
      PlayerSide side,
      Integer ratingBefore,
      Integer ratingAfter,
      MatchPlayerResult result,
      Instant joinedAt,
      Instant readyAt) {
    return new MatchPlayer(userId, side, ratingBefore, ratingAfter, result, joinedAt, readyAt);
  }

  /** Registra a confirmação de "pronto"; repetir a confirmação mantém o primeiro horário. */
  void markReady(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    if (readyAt == null) {
      readyAt = now;
    }
  }

  public boolean isReady() {
    return readyAt != null;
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

  /** Momento em que o jogador confirmou estar pronto; {@code null} enquanto não confirmou. */
  public Instant getReadyAt() {
    return readyAt;
  }
}
