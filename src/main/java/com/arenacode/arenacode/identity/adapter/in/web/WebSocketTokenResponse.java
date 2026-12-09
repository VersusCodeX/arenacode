package com.arenacode.arenacode.identity.adapter.in.web;

import java.time.Instant;

/** Token de handshake WebSocket: conectar em {@code /ws?token=...} antes de {@code expiresAt}. */
public record WebSocketTokenResponse(String token, Instant expiresAt) {}
