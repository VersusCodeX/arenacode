package com.arenacode.arenacode.submission.adapter.out.sandbox;

import com.arenacode.arenacode.submission.adapter.out.sandbox.ContainerRunner.ContainerRun;
import com.arenacode.arenacode.submission.adapter.out.sandbox.SandboxProperties.LanguageRuntime;
import com.arenacode.arenacode.submission.application.CompilationOutcome;
import com.arenacode.arenacode.submission.application.CompiledProgram;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import com.arenacode.arenacode.submission.application.RunOutcome;
import com.arenacode.arenacode.submission.application.SandboxClient;
import com.arenacode.arenacode.submission.application.SandboxException;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Executor sandbox sobre o CLI do Docker (ADR 0005, C4 "Segurança do sandbox").
 *
 * <p>Cada compilação e cada caso de teste usa um container descartável da imagem pré-aprovada da
 * linguagem, com rede desligada, rootfs somente leitura, {@code /sandbox} em {@code tmpfs}, usuário
 * sem privilégios, nenhuma capability, limite de CPU, memória e processos, e prazo imposto por
 * fora. Os arquivos entram por {@code stdin} como {@code tar}; nada do worker é montado no
 * container.
 */
@Component
@Profile("worker")
public class DockerSandboxClient implements SandboxClient {

  static final String SANDBOX_USER = "10001:10001";
  static final String CONTAINER_PREFIX = "arenacode-sandbox-";
  private static final String COMPILE = "/opt/judge/compile";
  private static final String RUN = "/opt/judge/run";
  private static final String TMP_SIZE = "16m";
  private static final int DOCKER_ERROR = 125;

  /**
   * Saída do script de compilação para erro de compilação. Não é 1 porque o CLI do Docker também
   * sai com 1 quando não alcança o daemon, e isso é falha do sandbox (issue #66).
   */
  static final int COMPILATION_FAILED = 65;

  private static final int KILLED = 137;

  private final SandboxProperties properties;
  private final ContainerRunner runner;

  @Autowired
  public DockerSandboxClient(SandboxProperties properties) {
    this(properties, new ContainerRunner(properties.dockerCommand()));
  }

  DockerSandboxClient(SandboxProperties properties, ContainerRunner runner) {
    this.properties = properties;
    this.runner = runner;
  }

  @Override
  public CompilationOutcome compile(ProgrammingLanguage language, String sourceCode) {
    LanguageRuntime runtime = runtime(language);
    String name = containerName();
    byte[] stdin =
        TarArchive.of(Map.of(runtime.sourceFile(), sourceCode.getBytes(StandardCharsets.UTF_8)));
    ContainerRun run =
        runner.run(
            dockerRun(name, runtime, properties.compileMemory().toBytes(), List.of(COMPILE)),
            name,
            stdin,
            properties.maxProgramSize().toBytes(),
            properties.maxDiagnosticsSize().toBytes(),
            properties.compileTimeout());

    String diagnostics = new String(run.stderr(), StandardCharsets.UTF_8);
    if (run.timedOut()) {
      return CompilationOutcome.failed(
          "Compilation exceeded the time limit of %ds"
              .formatted(properties.compileTimeout().toSeconds()));
    }
    if (run.stdoutOverflow()) {
      return CompilationOutcome.failed(
          "Compiled program exceeds the limit of %d bytes"
              .formatted(properties.maxProgramSize().toBytes()));
    }
    return switch (run.exitCode()) {
      case 0 -> {
        if (run.stdout().length == 0) {
          throw new SandboxException("Compilation produced no program");
        }
        yield CompilationOutcome.succeeded(new CompiledProgram(run.stdout()), diagnostics);
      }
      case COMPILATION_FAILED -> CompilationOutcome.failed(diagnostics);
      default -> throw failure("Compilation", run);
    };
  }

  @Override
  public RunOutcome run(
      ProgrammingLanguage language, CompiledProgram program, String input, ResourceLimits limits) {
    LanguageRuntime runtime = runtime(language);
    String name = containerName();
    long timeoutMs = limits.timeLimitMs() + runtime.startupAllowance().toMillis();
    long memoryBytes = limits.memoryLimitKb() * 1024L + runtime.memoryOverhead().toBytes();

    Map<String, byte[]> files = new LinkedHashMap<>();
    files.put("program.jar", program.content());
    files.put("input", input.getBytes(StandardCharsets.UTF_8));
    List<String> command =
        List.of(
            RUN,
            Long.toString(timeoutMs),
            Integer.toString(limits.memoryLimitKb()),
            Long.toString(properties.maxDiagnosticsSize().toBytes()));
    ContainerRun run =
        runner.run(
            dockerRun(name, runtime, memoryBytes, command),
            name,
            TarArchive.of(files),
            properties.maxOutputSize().toBytes(),
            properties.maxDiagnosticsSize().toBytes() + 1024,
            Duration.ofMillis(timeoutMs).plus(properties.containerOverhead()));

    if (run.stdoutOverflow()) {
      return RunOutcome.stopped(RunOutcome.Status.OUTPUT_LIMIT_EXCEEDED, null, null);
    }
    if (run.timedOut()) {
      return RunOutcome.stopped(RunOutcome.Status.TIME_LIMIT_EXCEEDED, (int) timeoutMs, null);
    }
    RunReport report = RunReport.parse(run.stderr()).orElse(null);
    if (report == null) {
      if (run.exitCode() == KILLED) {
        // O OOM killer derrubou o container inteiro antes do relatório.
        return RunOutcome.stopped(RunOutcome.Status.MEMORY_LIMIT_EXCEEDED, null, null);
      }
      throw failure("Run", run);
    }
    if (report.timedOut()) {
      return RunOutcome.stopped(
          RunOutcome.Status.TIME_LIMIT_EXCEEDED, report.timeMs(), report.measuredMemoryKb());
    }
    if (report.oom()) {
      return RunOutcome.stopped(
          RunOutcome.Status.MEMORY_LIMIT_EXCEEDED, report.timeMs(), report.measuredMemoryKb());
    }
    return RunOutcome.completed(
        report.exitCode(),
        new String(run.stdout(), StandardCharsets.UTF_8),
        report.timeMs(),
        report.measuredMemoryKb());
  }

  /** Argumentos do {@code docker run}; nenhum vem do cliente além dos arquivos no {@code stdin}. */
  List<String> dockerRun(
      String name, LanguageRuntime runtime, long memoryBytes, List<String> command) {
    List<String> args = new ArrayList<>();
    args.addAll(List.of(properties.dockerCommand(), "run", "--rm", "-i", "--name", name));
    args.addAll(List.of("--label", "arenacode.sandbox=true", "--pull", "never"));
    args.addAll(List.of("--network", "none", "--ipc", "none", "--log-driver", "none"));
    args.addAll(List.of("--read-only", "--user", SANDBOX_USER));
    args.addAll(List.of("--cap-drop", "ALL", "--security-opt", "no-new-privileges"));
    args.addAll(
        List.of(
            "--tmpfs",
            "/sandbox:rw,nosuid,nodev,noexec,mode=1777,size="
                + properties.workspaceSize().toBytes(),
            "--tmpfs",
            "/tmp:rw,nosuid,nodev,noexec,mode=1777,size=" + TMP_SIZE));
    args.addAll(
        List.of(
            "--pids-limit",
            Integer.toString(properties.pidsLimit()),
            "--cpus",
            Double.toString(properties.cpus()),
            "--memory",
            Long.toString(memoryBytes),
            "--memory-swap",
            Long.toString(memoryBytes),
            "--ulimit",
            "core=0"));
    args.add(runtime.image());
    args.addAll(command);
    return args;
  }

  private LanguageRuntime runtime(ProgrammingLanguage language) {
    LanguageRuntime runtime = properties.languages().get(language);
    if (runtime == null || runtime.image() == null || runtime.sourceFile() == null) {
      throw new SandboxException("No sandbox image is configured for " + language);
    }
    return runtime;
  }

  private static String containerName() {
    return CONTAINER_PREFIX + UUID.randomUUID();
  }

  /**
   * Falha do sandbox. Só inclui o {@code stderr} quando o próprio Docker falhou (código 125), caso
   * em que nenhum código do usuário rodou.
   */
  private static SandboxException failure(String step, ContainerRun run) {
    String detail = "";
    if (run.exitCode() == DOCKER_ERROR) {
      String stderr = new String(run.stderr(), StandardCharsets.UTF_8).strip();
      detail = ": " + stderr.substring(0, Math.min(stderr.length(), 300));
    }
    return new SandboxException(
        "%s failed in the sandbox with exit code %d%s".formatted(step, run.exitCode(), detail));
  }
}
