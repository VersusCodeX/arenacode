package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.PlayerSide;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Mapeamento JPA de {@code match_players}. A coluna {@code in_progress} é mantida pelo banco. */
@Entity
@Table(name = "match_players")
class MatchPlayerJpaEntity {

  @EmbeddedId private MatchPlayerId id;

  @MapsId("matchId")
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "match_id")
  private MatchJpaEntity match;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PlayerSide side;

  @Column(name = "rating_before")
  private Integer ratingBefore;

  @Column(name = "rating_after")
  private Integer ratingAfter;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MatchPlayerResult result;

  @Column(name = "joined_at", nullable = false)
  private Instant joinedAt;

  @Column(name = "ready_at")
  private Instant readyAt;

  protected MatchPlayerJpaEntity() {}

  MatchPlayerJpaEntity(
      MatchJpaEntity match,
      UUID userId,
      PlayerSide side,
      Integer ratingBefore,
      Integer ratingAfter,
      MatchPlayerResult result,
      Instant joinedAt,
      Instant readyAt) {
    this.id = new MatchPlayerId(match.getId(), userId);
    this.match = match;
    this.side = side;
    this.ratingBefore = ratingBefore;
    this.ratingAfter = ratingAfter;
    this.result = result;
    this.joinedAt = joinedAt;
    this.readyAt = readyAt;
  }

  MatchPlayerId getId() {
    return id;
  }

  PlayerSide getSide() {
    return side;
  }

  Integer getRatingBefore() {
    return ratingBefore;
  }

  Integer getRatingAfter() {
    return ratingAfter;
  }

  MatchPlayerResult getResult() {
    return result;
  }

  Instant getJoinedAt() {
    return joinedAt;
  }

  Instant getReadyAt() {
    return readyAt;
  }
}
