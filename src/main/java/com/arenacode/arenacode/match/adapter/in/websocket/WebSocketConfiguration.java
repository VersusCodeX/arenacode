package com.arenacode.arenacode.match.adapter.in.websocket;

import com.arenacode.arenacode.identity.application.WebSocketTokenService;
import com.arenacode.arenacode.match.application.MatchSnapshotService;
import java.security.Principal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

/**
 * WebSocket com STOMP em {@code /ws} (RF08, issue #37). Na Fase 1 o broker é o simples, em memória,
 * dentro da API; o gateway separado do C4 vem com a escala (Fase 5).
 *
 * <p>O cliente conecta com o token de handshake, assina {@code /topic/matches/{id}} e só recebe
 * eventos. O estado completo vem do {@code GET /api/v1/matches/{id}} (snapshot).
 */
@Configuration
@Profile("!worker")
@EnableWebSocketMessageBroker
class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer {

  static final String ENDPOINT = "/ws";

  private final WebSocketTokenService tokenService;
  private final MatchSnapshotService snapshotService;
  private final RealtimeProperties properties;
  private final TaskScheduler heartbeatScheduler;

  WebSocketConfiguration(
      WebSocketTokenService tokenService,
      MatchSnapshotService snapshotService,
      RealtimeProperties properties,
      @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
    this.tokenService = tokenService;
    this.snapshotService = snapshotService;
    this.properties = properties;
    this.heartbeatScheduler = heartbeatScheduler;
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry
        .addEndpoint(ENDPOINT)
        .setAllowedOriginPatterns(properties.allowedOrigins().toArray(String[]::new))
        .addInterceptors(new HandshakeTokenInterceptor(tokenService))
        .setHandshakeHandler(new PrincipalHandshakeHandler());
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    long heartbeat = properties.heartbeat().toMillis();
    registry
        .enableSimpleBroker("/topic")
        .setHeartbeatValue(new long[] {heartbeat, heartbeat})
        .setTaskScheduler(heartbeatScheduler);
    // O canal de saída usa um pool de threads: sem isso, duas mensagens para a mesma sessão podem
    // trocar de lugar e o cliente veria a sequência dos eventos fora de ordem (issue #64).
    registry.setPreservePublishOrder(true);
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(new MatchTopicAuthorizationInterceptor(snapshotService));
  }

  /** Usa como usuário da conexão o principal que o {@link HandshakeTokenInterceptor} validou. */
  private static final class PrincipalHandshakeHandler extends DefaultHandshakeHandler {
    @Override
    protected Principal determineUser(
        ServerHttpRequest request, WebSocketHandler wsHandler, Map<String, Object> attributes) {
      return (Principal) attributes.get(HandshakeTokenInterceptor.PRINCIPAL_ATTRIBUTE);
    }
  }
}
