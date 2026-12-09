package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.domain.MatchInvitation;
import java.time.Instant;

/**
 * Convite de sala privada. O {@code inviteToken} só aparece nesta resposta; o link de convite é
 * montado pelo frontend com o id da sala e o token.
 */
public record InvitationResponse(String inviteToken, Instant expiresAt) {

  static InvitationResponse from(MatchInvitation.Issued issued) {
    return new InvitationResponse(issued.rawToken(), issued.invitation().getExpiresAt());
  }
}
