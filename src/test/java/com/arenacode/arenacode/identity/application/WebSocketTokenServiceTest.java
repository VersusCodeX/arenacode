package com.arenacode.arenacode.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.arenacode.arenacode.identity.config.JwtConfig;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class WebSocketTokenServiceTest {

  private static final String SECRET = "test-secret-with-at-least-thirty-two-bytes!!";
  private static final JwtConfig CONFIG =
      new JwtConfig(SECRET, "arenacode.test", Duration.ofMinutes(15));
  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");

  private final JwtEncoder encoder = encoder(SECRET);
  private final UUID userId = UUID.randomUUID();

  @Test
  void issuedTokenShouldIdentifyTheUserForSixtySeconds() {
    WebSocketTokenService service = service(NOW);

    WebSocketTokenService.IssuedToken issued = service.issue(userId);

    assertThat(issued.expiresAt()).isEqualTo(NOW.plusSeconds(60));
    assertThat(service.verify(issued.token())).contains(userId);
  }

  @Test
  void expiredTokenShouldBeRefused() {
    String token = service(NOW).issue(userId).token();

    assertThat(service(NOW.plusSeconds(66)).verify(token)).isEmpty();
  }

  @Test
  void accessTokenShouldBeRefused() {
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(CONFIG.issuer())
            .issuedAt(NOW)
            .expiresAt(NOW.plusSeconds(900))
            .subject(userId.toString())
            .build();
    String accessToken =
        encoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();

    assertThat(service(NOW).verify(accessToken)).isEmpty();
  }

  @Test
  void tokenSignedWithAnotherKeyOrMalformedShouldBeRefused() {
    String forged =
        new WebSocketTokenService(
                encoder("another-secret-with-at-least-thirty-two-bytes"),
                CONFIG,
                Clock.fixed(NOW, ZoneOffset.UTC))
            .issue(userId)
            .token();

    WebSocketTokenService service = service(NOW);
    assertThat(service.verify(forged)).isEmpty();
    assertThat(service.verify("not-a-jwt")).isEmpty();
    assertThat(service.verify("")).isEmpty();
    assertThat(service.verify(null)).isEmpty();
  }

  private WebSocketTokenService service(Instant now) {
    return new WebSocketTokenService(encoder, CONFIG, Clock.fixed(now, ZoneOffset.UTC));
  }

  private static JwtEncoder encoder(String secret) {
    OctetSequenceKey jwk =
        new OctetSequenceKey.Builder(secret.getBytes(StandardCharsets.UTF_8))
            .algorithm(JWSAlgorithm.HS256)
            .build();
    return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
  }
}
