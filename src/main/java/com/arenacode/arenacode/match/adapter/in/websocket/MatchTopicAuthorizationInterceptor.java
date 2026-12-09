package com.arenacode.arenacode.match.adapter.in.websocket;

import com.arenacode.arenacode.match.application.MatchSnapshotService;
import java.security.Principal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

/**
 * Autoriza cada frame do cliente (C4: "autorização reavaliada por destino/tópico").
 *
 * <ul>
 *   <li>{@code CONNECT} exige o usuário do handshake;
 *   <li>{@code SUBSCRIBE} só em {@code /topic/matches/{id}} de partida que o usuário pode
 *       acompanhar;
 *   <li>{@code SEND} é recusado: o cliente só recebe eventos.
 * </ul>
 *
 * <p>Uma recusa vira um frame {@code ERROR} e encerra a conexão. A mensagem é genérica, para não
 * revelar se uma sala privada existe.
 */
class MatchTopicAuthorizationInterceptor implements ChannelInterceptor {

  static final String ACCESS_DENIED = "Access denied";

  private final MatchSnapshotService snapshotService;

  MatchTopicAuthorizationInterceptor(MatchSnapshotService snapshotService) {
    this.snapshotService = snapshotService;
  }

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor =
        MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null || accessor.getCommand() == null) {
      return message;
    }
    StompCommand command = accessor.getCommand();
    switch (command) {
      case CONNECT, STOMP -> userOf(accessor.getUser());
      case SUBSCRIBE -> authorizeSubscription(accessor);
      case SEND -> throw new MessageDeliveryException(ACCESS_DENIED);
      default -> {
        // UNSUBSCRIBE, DISCONNECT, ACK etc. não precisam de autorização.
      }
    }
    return message;
  }

  private void authorizeSubscription(StompHeaderAccessor accessor) {
    UUID userId = userOf(accessor.getUser());
    Optional<UUID> matchId = MatchTopics.matchIdOf(accessor.getDestination());
    if (matchId.isEmpty() || !snapshotService.canWatch(matchId.get(), userId)) {
      throw new MessageDeliveryException(ACCESS_DENIED);
    }
  }

  private static UUID userOf(Principal principal) {
    if (principal instanceof WebSocketPrincipal webSocketPrincipal) {
      return webSocketPrincipal.userId();
    }
    throw new MessageDeliveryException(ACCESS_DENIED);
  }
}
