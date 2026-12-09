package com.arenacode.arenacode.match.adapter.in.web;

import jakarta.validation.constraints.Size;

/** Corpo opcional de {@code POST /api/v1/matches/{id}/join}; o token é exigido em sala privada. */
public record JoinMatchRequest(@Size(max = 128) String inviteToken) {}
