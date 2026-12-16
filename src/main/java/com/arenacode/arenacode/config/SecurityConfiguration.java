package com.arenacode.arenacode.config;

import com.arenacode.arenacode.identity.application.WebSocketTokenService;
import com.arenacode.arenacode.identity.config.CustomJwtAuthenticationConverter;
import com.arenacode.arenacode.identity.config.JwtConfig;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, CustomJwtAuthenticationConverter jwtAuthenticationConverter)
      throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/api/v1/auth/login",
                        "/api/v1/auth/register",
                        "/api/v1/auth/guest",
                        "/api/v1/health",
                        "/actuator/health",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/v3/api-docs",
                        "/v3/api-docs/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        // Handshake WebSocket: autenticado pelo token de handshake (issue #37).
                        "/ws")
                    .permitAll()
                    .requestMatchers("/api/v1/me")
                    .authenticated()
                    // Gestão de conteúdo: só ADMIN e MODERATOR (RF02, issue #25).
                    .requestMatchers("/api/v1/admin/**")
                    .hasAnyRole("ADMIN", "MODERATOR")
                    .anyRequest()
                    .authenticated())
        // Papéis da claim "roles" viram autoridades ROLE_*.
        .oauth2ResourceServer(
            oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
        .build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  JwtEncoder jwtEncoder(JwtConfig jwtConfig) {
    OctetSequenceKey jwk =
        new OctetSequenceKey.Builder(jwtConfig.secret().getBytes(StandardCharsets.UTF_8))
            .algorithm(JWSAlgorithm.HS256)
            .keyID("arenacode-test-key")
            .build();

    return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(jwk)));
  }

  @Bean
  JwtDecoder jwtDecoder(JwtConfig jwtConfig) {
    SecretKey key =
        new SecretKeySpec(jwtConfig.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256)
            .build();
    // Tokens de uso específico (como o de handshake WebSocket) não valem para a API HTTP.
    OAuth2TokenValidator<Jwt> accessTokensOnly =
        token ->
            token.hasClaim(WebSocketTokenService.TOKEN_USE_CLAIM)
                ? OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                        OAuth2ErrorCodes.INVALID_TOKEN, "This token is not an access token", null))
                : OAuth2TokenValidatorResult.success();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(jwtConfig.issuer()), accessTokensOnly));
    return decoder;
  }
}
