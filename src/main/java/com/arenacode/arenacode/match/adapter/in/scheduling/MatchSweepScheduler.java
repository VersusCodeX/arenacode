package com.arenacode.arenacode.match.adapter.in.scheduling;

import com.arenacode.arenacode.match.application.MatchSweeper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Roda {@link MatchSweeper} em intervalo fixo ({@code app.match.scheduler.interval}). Desligável
 * por {@code app.match.scheduler.enabled=false}, como no perfil de testes.
 *
 * <p>Na Fase 1 a API roda numa instância só. Com mais de uma, as passadas concorrentes continuam
 * corretas, porque cada decisão trava a linha da partida, mas fazem trabalho repetido.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
    prefix = "app.match.scheduler",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
class MatchSweepScheduler {

  private final MatchSweeper sweeper;

  MatchSweepScheduler(MatchSweeper sweeper) {
    this.sweeper = sweeper;
  }

  @Scheduled(
      fixedDelayString = "${app.match.scheduler.interval:5s}",
      initialDelayString = "${app.match.scheduler.interval:5s}")
  void sweep() {
    sweeper.sweep();
  }
}
