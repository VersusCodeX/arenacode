package com.arenacode.arenacode.match.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Chave composta de {@code match_players}: (match_id, user_id). */
@Embeddable
public class MatchPlayerId implements Serializable {

  private static final long serialVersionUID = 1L;

  @Column(name = "match_id", nullable = false)
  private UUID matchId;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  protected MatchPlayerId() {}

  MatchPlayerId(UUID matchId, UUID userId) {
    this.matchId = matchId;
    this.userId = userId;
  }

  UUID getMatchId() {
    return matchId;
  }

  UUID getUserId() {
    return userId;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof MatchPlayerId that)) {
      return false;
    }
    return Objects.equals(matchId, that.matchId) && Objects.equals(userId, that.userId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(matchId, userId);
  }
}
