package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.domain.InvitationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Mapeamento JPA de {@code match_invitations}. */
@Entity
@Table(name = "match_invitations")
class MatchInvitationJpaEntity {

  @Id private UUID id;

  @Column(name = "match_id", nullable = false, updatable = false)
  private UUID matchId;

  @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
  private String tokenHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private InvitationStatus status;

  @Column(name = "invited_by", updatable = false)
  private UUID invitedBy;

  @Column(name = "accepted_by")
  private UUID acceptedBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "accepted_at")
  private Instant acceptedAt;

  protected MatchInvitationJpaEntity() {}

  MatchInvitationJpaEntity(
      UUID id,
      UUID matchId,
      String tokenHash,
      InvitationStatus status,
      UUID invitedBy,
      UUID acceptedBy,
      Instant createdAt,
      Instant expiresAt,
      Instant acceptedAt) {
    this.id = id;
    this.matchId = matchId;
    this.tokenHash = tokenHash;
    this.status = status;
    this.invitedBy = invitedBy;
    this.acceptedBy = acceptedBy;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
    this.acceptedAt = acceptedAt;
  }

  UUID getId() {
    return id;
  }

  UUID getMatchId() {
    return matchId;
  }

  String getTokenHash() {
    return tokenHash;
  }

  InvitationStatus getStatus() {
    return status;
  }

  UUID getInvitedBy() {
    return invitedBy;
  }

  UUID getAcceptedBy() {
    return acceptedBy;
  }

  Instant getCreatedAt() {
    return createdAt;
  }

  Instant getExpiresAt() {
    return expiresAt;
  }

  Instant getAcceptedAt() {
    return acceptedAt;
  }
}
