package com.arenacode.arenacode.match.config;

import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans do módulo de partidas. */
@Configuration
class MatchConfiguration {

  /**
   * Relógio do servidor, fonte de verdade do tempo das partidas; substituível em testes.
   *
   * <p>Anda em microssegundos, a precisão do PostgreSQL: o horário entregue ao vivo nos eventos é o
   * mesmo que fica gravado (por exemplo, {@code SUBMISSION_RECEIVED} e o {@code submitted_at} da
   * submissão).
   */
  @Bean
  @ConditionalOnMissingBean
  Clock clock() {
    return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
  }
}
