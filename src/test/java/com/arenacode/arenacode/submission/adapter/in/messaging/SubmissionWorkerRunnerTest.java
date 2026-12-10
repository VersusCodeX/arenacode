package com.arenacode.arenacode.submission.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.arenacode.arenacode.submission.application.SubmissionWorker;
import com.arenacode.arenacode.submission.application.WorkerProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Laços do processo worker (issue #40). */
class SubmissionWorkerRunnerTest {

  @TempDir Path dir;

  @Test
  void shouldPollRecoverAndTouchTheHeartbeatUntilStopped() throws Exception {
    Path heartbeat = dir.resolve("alive");
    SubmissionWorker worker = mock(SubmissionWorker.class);
    when(worker.processNext()).thenReturn(true, false);
    when(worker.recoverExpiredClaims()).thenThrow(new IllegalStateException("db down"));
    SubmissionWorkerRunner runner =
        new SubmissionWorkerRunner(
            worker,
            new WorkerProperties(
                true,
                2,
                Duration.ofMillis(20),
                Duration.ofMinutes(5),
                3,
                Duration.ofMillis(30),
                50,
                heartbeat,
                Duration.ofMillis(30),
                Duration.ofSeconds(5)));

    runner.start();
    try {
      assertThat(runner.isRunning()).isTrue();
      verify(worker, timeout(5_000).atLeast(4)).processNext();
      verify(worker, timeout(5_000).atLeast(2)).recoverExpiredClaims();
      assertThat(Files.exists(heartbeat)).isTrue();
    } finally {
      runner.stop();
    }

    assertThat(runner.isRunning()).isFalse();
    int calls = mockingDetails(worker).getInvocations().size();
    Thread.sleep(100);
    assertThat(mockingDetails(worker).getInvocations()).hasSize(calls);
    verify(worker, atLeast(1)).processNext();
  }
}
