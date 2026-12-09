package com.arenacode.arenacode.match.config;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans do módulo de partidas. */
@Configuration
class MatchConfiguration {

  /** Relógio do servidor, fonte de verdade do tempo das partidas; substituível em testes. */
  @Bean
  @ConditionalOnMissingBean
  Clock clock() {
    return Clock.systemUTC();
  }
}
