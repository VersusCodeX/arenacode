package com.arenacode.arenacode.match.domain;

/**
 * Estado de um convite para sala privada. A expiração por tempo é verificada em {@code isUsable}.
 */
public enum InvitationStatus {
  PENDING,
  ACCEPTED,
  REVOKED,
  EXPIRED,
  DECLINED
}
