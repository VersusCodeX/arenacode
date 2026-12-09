package com.arenacode.arenacode.identity.application;

import com.arenacode.arenacode.identity.config.JwtConfig;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

/**
 * Token de curta duração para o handshake WebSocket (RF08, C4 "Controles essenciais"; {@code
 * JwtService.issueWebSocketToken} no diagrama de classes).
 *
 * <p>O navegador não envia o cabeçalho {@code Authorization} no WebSocket, então o token vai na URL
 * do handshake. Por isso ele vale só 60 s e só para o handshake: a API HTTP o recusa, e o WebSocket
 * recusa o access token comum, que assim nunca aparece em URL nem em log de acesso.
 */
@Service
public class WebSocketTokenService {

  /** Claim que marca o uso do token; access tokens não o têm. */
  public static final String TOKEN_USE_CLAIM = "token_use";

  public static final String WEBSOCKET_TOKEN_USE = "websocket";
  public static final Duration TTL = Duration.ofSeconds(60);
  private static final Duration CLOCK_SKEW = Duration.ofSeconds(5);

  private final JwtEncoder jwtEncoder;
  private final JwtDecoder decoder;
  private final String issuer;
  private final Clock clock;

  public WebSocketTokenService(JwtEncoder jwtEncoder, JwtConfig jwtConfig, Clock clock) {
    this.jwtEncoder = jwtEncoder;
    this.issuer = jwtConfig.issuer();
    this.clock = clock;
    NimbusJwtDecoder nimbus =
        NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(
                    jwtConfig.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator(CLOCK_SKEW);
    timestamps.setClock(clock);
    OAuth2TokenValidator<Jwt> validator =
        new DelegatingOAuth2TokenValidator<>(
            timestamps,
            new JwtIssuerValidator(issuer),
            new JwtClaimValidator<String>(TOKEN_USE_CLAIM, WEBSOCKET_TOKEN_USE::equals));
    nimbus.setJwtValidator(validator);
    this.decoder = nimbus;
  }

  /** Emite um token de handshake para o usuário autenticado. */
  public IssuedToken issue(UUID userId) {
    Instant now = clock.instant();
    Instant expiresAt = now.plus(TTL);
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .issuedAt(now)
            .expiresAt(expiresAt)
            .subject(userId.toString())
            .claim(TOKEN_USE_CLAIM, WEBSOCKET_TOKEN_USE)
            .build();
    String token =
        jwtEncoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
    return new IssuedToken(token, expiresAt);
  }

  /**
   * Usuário do token de handshake, ou vazio se o token é inválido, expirou ou não é de handshake.
   */
  public Optional<UUID> verify(String token) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.of(UUID.fromString(decoder.decode(token).getSubject()));
    } catch (JwtException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  public record IssuedToken(String token, Instant expiresAt) {}
}
