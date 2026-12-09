package com.arenacode.arenacode.match.adapter.in.web;

/** Resposta de criação de sala; {@code invitation} só existe em sala privada. */
public record CreateMatchResponse(MatchResponse match, InvitationResponse invitation) {}
