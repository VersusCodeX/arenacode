package com.arenacode.arenacode.match.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração das partidas ({@code app.match.*}).
 *
 * @param defaultDuration duração das partidas criadas (requirements.md, RF03)
 * @param waitingTimeout tempo máximo de uma sala aguardando oponente antes de expirar
 * @param readyTimeout tempo máximo de uma sala completa aguardando os dois "pronto" antes de
 *     expirar
 * @param scheduler relógio que encerra partidas e expira salas
 */
@ConfigurationProperties(prefix = "app.match")
public record MatchProperties(
    @DefaultValue("30m") Duration defaultDuration,
    @DefaultValue("24h") Duration waitingTimeout,
    @DefaultValue("5m") Duration readyTimeout,
    @DefaultValue Scheduler scheduler) {

  /**
   * @param enabled liga o job agendado; desligado nos testes, que avançam o relógio diretamente
   * @param interval intervalo entre execuções (lido também por {@code @Scheduled})
   * @param batchSize máximo de partidas tratadas por categoria em cada execução
   */
  public record Scheduler(
      @DefaultValue("true") boolean enabled,
      @DefaultValue("5s") Duration interval,
      @DefaultValue("100") int batchSize) {}
}
