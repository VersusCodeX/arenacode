package com.arenacode.arenacode.match.adapter.in.websocket;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração do WebSocket ({@code app.realtime.*}, issue #37).
 *
 * @param allowedOrigins padrões de origem aceitos no handshake (o frontend)
 * @param heartbeat intervalo de heartbeat STOMP nos dois sentidos, para derrubar conexões mortas
 */
@ConfigurationProperties(prefix = "app.realtime")
public record RealtimeProperties(
    @DefaultValue({"http://localhost:*", "http://127.0.0.1:*"}) List<String> allowedOrigins,
    @DefaultValue("10s") Duration heartbeat) {

  public RealtimeProperties {
    allowedOrigins = List.copyOf(allowedOrigins);
  }
}
