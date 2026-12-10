package com.arenacode.arenacode.submission.application;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Worker de execução ({@code app.worker.*}, ADR 0006). Lido somente no perfil {@code worker}.
 *
 * @param enabled liga os laços de consumo da fila; desligado nos testes, que chamam {@link
 *     SubmissionWorker} diretamente
 * @param concurrency submissões avaliadas ao mesmo tempo por processo
 * @param pollInterval espera depois de encontrar a fila vazia
 * @param claimTimeout reivindicação {@code RUNNING} mais antiga que isso é dada como perdida
 * @param maxAttempts tentativas antes de encerrar a submissão em {@code SYSTEM_ERROR}
 * @param recoveryInterval intervalo entre as buscas por reivindicações perdidas
 * @param recoveryBatchSize reivindicações recuperadas por busca
 * @param heartbeatFile arquivo tocado periodicamente; o healthcheck do container olha a data dele
 * @param heartbeatInterval intervalo entre os toques no arquivo de heartbeat
 * @param shutdownTimeout espera pelas avaliações em andamento ao encerrar o processo
 */
@ConfigurationProperties(prefix = "app.worker")
public record WorkerProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("2") int concurrency,
    @DefaultValue("1s") Duration pollInterval,
    @DefaultValue("5m") Duration claimTimeout,
    @DefaultValue("3") int maxAttempts,
    @DefaultValue("30s") Duration recoveryInterval,
    @DefaultValue("50") int recoveryBatchSize,
    @DefaultValue("/tmp/arenacode-worker.alive") Path heartbeatFile,
    @DefaultValue("10s") Duration heartbeatInterval,
    @DefaultValue("30s") Duration shutdownTimeout) {

  public WorkerProperties {
    if (concurrency < 1 || maxAttempts < 1 || recoveryBatchSize < 1) {
      throw new IllegalArgumentException(
          "concurrency, maxAttempts and recoveryBatchSize must be positive");
    }
  }
}
