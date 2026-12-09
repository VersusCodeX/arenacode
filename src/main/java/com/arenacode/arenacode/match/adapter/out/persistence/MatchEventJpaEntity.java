package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.domain.MatchEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Mapeamento JPA de {@code match_events}; só inserção, pois eventos não mudam (V11). */
@Entity
@Table(name = "match_events")
class MatchEventJpaEntity {

  @Id private UUID id;

  @Column(name = "match_id", nullable = false, updatable = false)
  private UUID matchId;

  @Column(name = "sequence_number", nullable = false, updatable = false)
  private long sequenceNumber;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 40)
  private MatchEventType type;

  @Column(name = "actor_user_id", updatable = false)
  private UUID actorUserId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, updatable = false, columnDefinition = "jsonb")
  private String payload;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  protected MatchEventJpaEntity() {}

  MatchEventJpaEntity(
      UUID matchId,
      long sequenceNumber,
      MatchEventType type,
      UUID actorUserId,
      String payload,
      Instant occurredAt) {
    this.id = UUID.randomUUID();
    this.matchId = matchId;
    this.sequenceNumber = sequenceNumber;
    this.type = type;
    this.actorUserId = actorUserId;
    this.payload = payload;
    this.occurredAt = occurredAt;
  }
}
