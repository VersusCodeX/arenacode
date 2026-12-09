package com.arenacode.arenacode.match.adapter.in.websocket;

import com.arenacode.arenacode.identity.application.WebSocketTokenService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Valida o token de handshake ({@code /ws?token=...}, emitido por {@code POST
 * /api/v1/auth/websocket-token}). Sem token válido, o handshake termina com {@code 401} e nenhuma
 * conexão é aberta (RF08).
 */
class HandshakeTokenInterceptor implements HandshakeInterceptor {

  static final String TOKEN_PARAMETER = "token";
  static final String PRINCIPAL_ATTRIBUTE = WebSocketPrincipal.class.getName();

  private final WebSocketTokenService tokenService;

  HandshakeTokenInterceptor(WebSocketTokenService tokenService) {
    this.tokenService = tokenService;
  }

  @Override
  public boolean beforeHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Map<String, Object> attributes) {
    String token =
        UriComponentsBuilder.fromUri(request.getURI())
            .build()
            .getQueryParams()
            .getFirst(TOKEN_PARAMETER);
    Optional<UUID> userId = tokenService.verify(token);
    if (userId.isEmpty()) {
      response.setStatusCode(HttpStatus.UNAUTHORIZED);
      return false;
    }
    attributes.put(PRINCIPAL_ATTRIBUTE, new WebSocketPrincipal(userId.get()));
    return true;
  }

  @Override
  public void afterHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Exception exception) {}
}
