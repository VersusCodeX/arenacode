package com.arenacode.arenacode.match.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Convite por link para uma sala privada (RF03.3). Cada convite admite um único uso. */
public final class MatchInvitation {

  public static final Duration DEFAULT_TTL = Duration.ofHours(24);

  private final UUID id;
  private final UUID matchId;
  private final String tokenHash;
  private final UUID invitedBy;
  private final Instant createdAt;
  private final Instant expiresAt;
  private InvitationStatus status;
  private UUID acceptedBy;
  private Instant acceptedAt;

  private MatchInvitation(
      UUID id,
      UUID matchId,
      String tokenHash,
      InvitationStatus status,
      UUID invitedBy,
      UUID acceptedBy,
      Instant createdAt,
      Instant expiresAt,
      Instant acceptedAt) {
    this.id = Objects.requireNonNull(id, "id must not be null");
    this.matchId = Objects.requireNonNull(matchId, "matchId must not be null");
    this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash must not be null");
    this.status = Objects.requireNonNull(status, "status must not be null");
    this.invitedBy = invitedBy;
    this.acceptedBy = acceptedBy;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
    this.acceptedAt = acceptedAt;
    if (!expiresAt.isAfter(createdAt)) {
      throw new IllegalArgumentException("expiresAt must be after createdAt");
    }
  }

  /** Gera um convite novo; o token bruto só existe no {@link Issued} devolvido. */
  public static Issued issue(UUID matchId, UUID invitedBy, Instant now, Duration ttl) {
    String rawToken = InviteToken.generate();
    MatchInvitation invitation =
        new MatchInvitation(
            UUID.randomUUID(),
            matchId,
            InviteToken.hash(rawToken),
            InvitationStatus.PENDING,
            invitedBy,
            null,
            now,
            now.plus(ttl),
            null);
    return new Issued(invitation, rawToken);
  }

  /** Reconstitui um convite já persistido. Uso restrito a adapters de persistência. */
  public static MatchInvitation restore(
      UUID id,
      UUID matchId,
      String tokenHash,
      InvitationStatus status,
      UUID invitedBy,
      UUID acceptedBy,
      Instant createdAt,
      Instant expiresAt,
      Instant acceptedAt) {
    return new MatchInvitation(
        id, matchId, tokenHash, status, invitedBy, acceptedBy, createdAt, expiresAt, acceptedAt);
  }

  public boolean isUsable(Instant now) {
    return status == InvitationStatus.PENDING && now.isBefore(expiresAt);
  }

  public void accept(UUID userId, Instant now) {
    Objects.requireNonNull(userId, "userId must not be null");
    if (!isUsable(now)) {
      throw new IllegalStateException("Invitation is not usable");
    }
    status = InvitationStatus.ACCEPTED;
    acceptedBy = userId;
    acceptedAt = now;
  }

  public void revoke() {
    if (status != InvitationStatus.PENDING) {
      throw new IllegalStateException("Only pending invitations can be revoked");
    }
    status = InvitationStatus.REVOKED;
  }

  public UUID getId() {
    return id;
  }

  public UUID getMatchId() {
    return matchId;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public InvitationStatus getStatus() {
    return status;
  }

  public UUID getInvitedBy() {
    return invitedBy;
  }

  public UUID getAcceptedBy() {
    return acceptedBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getAcceptedAt() {
    return acceptedAt;
  }

  /** Convite recém-gerado com o token bruto, que deve ser entregue ao criador e descartado. */
  public record Issued(MatchInvitation invitation, String rawToken) {}
}
