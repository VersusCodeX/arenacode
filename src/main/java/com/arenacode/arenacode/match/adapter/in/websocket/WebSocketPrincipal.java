package com.arenacode.arenacode.match.adapter.in.websocket;

import java.security.Principal;
import java.util.Objects;
import java.util.UUID;

/** Usuário autenticado no handshake, associado à conexão WebSocket. */
record WebSocketPrincipal(UUID userId) implements Principal {

  WebSocketPrincipal {
    Objects.requireNonNull(userId, "userId must not be null");
  }

  @Override
  public String getName() {
    return userId.toString();
  }
}
