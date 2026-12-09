package com.arenacode.arenacode.submission.adapter.out.sandbox;

import com.arenacode.arenacode.submission.application.SandboxException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Roda um {@code docker run -i} e controla o processo do CLI: envia o {@code stdin}, lê {@code
 * stdout} e {@code stderr} com limite e derruba o container ({@code docker rm -f}) quando o prazo
 * acaba ou a saída passa do limite.
 */
class ContainerRunner {

  private static final Logger log = LoggerFactory.getLogger(ContainerRunner.class);
  private static final Duration REMOVE_TIMEOUT = Duration.ofSeconds(15);
  private static final int BUFFER = 8192;

  private final String dockerCommand;

  ContainerRunner(String dockerCommand) {
    this.dockerCommand = dockerCommand;
  }

  ContainerRun run(
      List<String> command,
      String containerName,
      byte[] stdin,
      long maxStdout,
      long maxStderr,
      Duration deadline) {
    Process process;
    try {
      process = new ProcessBuilder(command).start();
    } catch (IOException e) {
      throw new SandboxException("Could not start the Docker CLI", e);
    }
    try (ExecutorService io = Executors.newVirtualThreadPerTaskExecutor()) {
      Future<Void> writer = io.submit(() -> write(process.getOutputStream(), stdin));
      Future<Capture> stdout =
          io.submit(
              () -> capture(process.getInputStream(), maxStdout, () -> remove(containerName)));
      Future<Capture> stderr = io.submit(() -> capture(process.getErrorStream(), maxStderr, null));

      boolean finished = process.waitFor(deadline.toMillis(), TimeUnit.MILLISECONDS);
      if (!finished) {
        remove(containerName);
        process.destroyForcibly();
        process.waitFor(REMOVE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      }
      writer.get(REMOVE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      Capture out = stdout.get(REMOVE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      Capture err = stderr.get(REMOVE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
      return new ContainerRun(
          finished ? process.exitValue() : -1, out.bytes(), out.overflow(), err.bytes(), !finished);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      remove(containerName);
      throw new SandboxException("Interrupted while waiting for the sandbox", e);
    } catch (ExecutionException | java.util.concurrent.TimeoutException e) {
      remove(containerName);
      throw new SandboxException("Could not read the sandbox output", e);
    } finally {
      process.destroyForcibly();
    }
  }

  /** Remove o container à força; o {@code --rm} cuida do caso normal. */
  void remove(String containerName) {
    try {
      Process remove =
          new ProcessBuilder(dockerCommand, "rm", "-f", containerName)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .start();
      if (!remove.waitFor(REMOVE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
        remove.destroyForcibly();
        log.warn("Timed out removing sandbox container {}", containerName);
      }
    } catch (IOException e) {
      log.warn("Could not remove sandbox container {}", containerName, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static Void write(OutputStream stdin, byte[] content) {
    try (stdin) {
      stdin.write(content);
    } catch (IOException e) {
      // O container pode sair antes de ler tudo (erro do Docker ou container derrubado).
    }
    return null;
  }

  /** Lê até {@code max} bytes; o excesso é descartado e avisado uma vez por {@code onOverflow}. */
  private static Capture capture(InputStream stream, long max, Runnable onOverflow)
      throws IOException {
    ByteArrayOutputStream kept = new ByteArrayOutputStream();
    boolean overflow = false;
    byte[] buffer = new byte[BUFFER];
    try (stream) {
      int read;
      while ((read = stream.read(buffer)) != -1) {
        long room = max - kept.size();
        if (room >= read) {
          kept.write(buffer, 0, read);
          continue;
        }
        if (room > 0) {
          kept.write(buffer, 0, (int) room);
        }
        if (!overflow) {
          overflow = true;
          if (onOverflow != null) {
            onOverflow.run();
          }
        }
      }
    }
    return new Capture(kept.toByteArray(), overflow);
  }

  private record Capture(byte[] bytes, boolean overflow) {}

  /**
   * @param exitCode código de saída do {@code docker run}; {@code -1} quando derrubado pelo prazo
   * @param stdoutOverflow a saída passou do limite e o container foi derrubado
   * @param timedOut o prazo externo acabou e o container foi derrubado
   */
  record ContainerRun(
      int exitCode, byte[] stdout, boolean stdoutOverflow, byte[] stderr, boolean timedOut) {}
}
