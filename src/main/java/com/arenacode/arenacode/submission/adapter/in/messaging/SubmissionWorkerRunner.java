package com.arenacode.arenacode.submission.adapter.in.messaging;

import com.arenacode.arenacode.submission.application.SubmissionWorker;
import com.arenacode.arenacode.submission.application.WorkerProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Laços do processo worker: {@code app.worker.concurrency} threads que consomem a fila, a busca
 * periódica por reivindicações perdidas e o toque no arquivo de heartbeat, que o healthcheck do
 * container acompanha. Desligável por {@code app.worker.enabled=false}, como nos testes.
 *
 * <p>Ao encerrar, para de reivindicar e espera as avaliações em andamento por até {@code
 * app.worker.shutdown-timeout}; o que não terminar fica {@code RUNNING} e é recuperado por outro
 * worker depois do {@code claim-timeout}.
 */
@Component
@Profile("worker")
@ConditionalOnProperty(
    prefix = "app.worker",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
class SubmissionWorkerRunner implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(SubmissionWorkerRunner.class);

  private final SubmissionWorker worker;
  private final WorkerProperties properties;
  private final List<Thread> pollers = new ArrayList<>();
  private ScheduledExecutorService maintenance;
  private volatile boolean running;

  SubmissionWorkerRunner(SubmissionWorker worker, WorkerProperties properties) {
    this.worker = worker;
    this.properties = properties;
  }

  @Override
  public synchronized void start() {
    if (running) {
      return;
    }
    running = true;
    maintenance =
        Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("worker-maintenance").daemon().factory());
    maintenance.scheduleWithFixedDelay(
        this::heartbeat, 0, properties.heartbeatInterval().toMillis(), TimeUnit.MILLISECONDS);
    maintenance.scheduleWithFixedDelay(
        this::recover,
        properties.recoveryInterval().toMillis(),
        properties.recoveryInterval().toMillis(),
        TimeUnit.MILLISECONDS);
    for (int i = 0; i < properties.concurrency(); i++) {
      pollers.add(Thread.ofPlatform().name("worker-poller-" + i).start(this::poll));
    }
    log.info("Submission worker started with {} pollers", properties.concurrency());
  }

  @Override
  public synchronized void stop() {
    if (!running) {
      return;
    }
    running = false;
    maintenance.shutdownNow();
    Instant deadline = Instant.now().plus(properties.shutdownTimeout());
    for (Thread poller : pollers) {
      joinUntil(poller, deadline);
    }
    pollers.forEach(Thread::interrupt);
    pollers.clear();
    log.info("Submission worker stopped");
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  private void poll() {
    while (running) {
      boolean processed;
      try {
        processed = worker.processNext();
      } catch (RuntimeException e) {
        log.error("Submission worker iteration failed", e);
        processed = false;
      }
      if (!processed && !pause(properties.pollInterval())) {
        return;
      }
    }
  }

  private void recover() {
    try {
      worker.recoverExpiredClaims();
    } catch (RuntimeException e) {
      log.error("Recovery of expired claims failed", e);
    }
  }

  private void heartbeat() {
    Path file = properties.heartbeatFile();
    try {
      if (Files.exists(file)) {
        Files.setLastModifiedTime(file, FileTime.from(Instant.now()));
      } else {
        Files.createFile(file);
      }
    } catch (IOException e) {
      log.warn("Could not touch heartbeat file {}", file, e);
    }
  }

  private static boolean pause(Duration duration) {
    try {
      Thread.sleep(duration);
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  private static void joinUntil(Thread thread, Instant deadline) {
    Duration remaining = Duration.between(Instant.now(), deadline);
    if (remaining.isNegative()) {
      return;
    }
    try {
      thread.join(remaining);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
