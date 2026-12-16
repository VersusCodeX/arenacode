package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arenacode.arenacode.submission.application.SandboxException;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

/** Sem Docker: configuração e argumentos do {@code docker run}. */
class DockerSandboxClientTest {

  @Test
  void defaultsShouldMatchTheDocumentedLimits() {
    SandboxProperties properties = SandboxTestProperties.java21(Map.of());

    assertThat(properties.dockerCommand()).isEqualTo("docker");
    assertThat(properties.pidsLimit()).isEqualTo(128);
    assertThat(properties.cpus()).isEqualTo(1.0);
    assertThat(properties.maxOutputSize()).isEqualTo(DataSize.ofMegabytes(1));
    assertThat(properties.maxOutputSize().toBytes()).isGreaterThanOrEqualTo(1_048_576);
    assertThat(properties.compileTimeout()).isEqualTo(Duration.ofSeconds(15));
    SandboxProperties.LanguageRuntime java =
        properties.languages().get(ProgrammingLanguage.JAVA_21);
    assertThat(java.startupAllowance()).isEqualTo(Duration.ofSeconds(1));
    assertThat(java.memoryOverhead()).isEqualTo(DataSize.ofMegabytes(256));
  }

  @Test
  void dockerRunShouldIsolateTheContainer() {
    SandboxProperties properties = SandboxTestProperties.java21(Map.of());
    DockerSandboxClient client = new DockerSandboxClient(properties);

    List<String> args =
        client.dockerRun(
            "arenacode-sandbox-test",
            properties.languages().get(ProgrammingLanguage.JAVA_21),
            1024,
            List.of("/opt/judge/run", "1000"));

    String joined = String.join(" ", args);
    assertThat(joined)
        .contains("run --rm -i --name arenacode-sandbox-test")
        .contains("--pull never")
        .contains("--network none")
        .contains("--read-only")
        .contains("--user 10001:10001")
        .contains("--cap-drop ALL")
        .contains("--security-opt no-new-privileges")
        .contains("--pids-limit 128")
        .contains("--cpus 1.0")
        .contains("--memory 1024 --memory-swap 1024")
        .contains("/sandbox:rw,nosuid,nodev,noexec,mode=1777,size=67108864")
        .doesNotContain("-v ", "--volume", "--mount", "docker.sock", "--privileged");
    assertThat(args.subList(args.size() - 3, args.size()))
        .containsExactly(SandboxTestProperties.JAVA21_IMAGE, "/opt/judge/run", "1000");
  }

  /**
   * O CLI do Docker sai com 1 quando não alcança o daemon; isso é falha do sandbox, não erro de
   * compilação do jogador (issue #66).
   */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void unreachableDockerDuringCompilationShouldBeASandboxFailure(@TempDir Path dir)
      throws IOException {
    Path fakeDocker = dir.resolve("docker");
    Files.writeString(
        fakeDocker,
        """
        #!/bin/sh
        cat > /dev/null
        echo "permission denied while trying to connect to the docker API" >&2
        exit 1
        """);
    Files.setPosixFilePermissions(fakeDocker, PosixFilePermissions.fromString("rwx------"));
    DockerSandboxClient client =
        new DockerSandboxClient(
            SandboxTestProperties.java21(
                Map.of("app.sandbox.docker-command", fakeDocker.toString())));

    assertThatThrownBy(() -> client.compile(ProgrammingLanguage.JAVA_21, "public class Main {}"))
        .isInstanceOf(SandboxException.class)
        .hasMessageContaining("exit code 1");
  }

  @Test
  void languageWithoutImageShouldFail() {
    DockerSandboxClient client = new DockerSandboxClient(SandboxTestProperties.java21(Map.of()));

    assertThatThrownBy(() -> client.compile(ProgrammingLanguage.PYTHON_3, "print(1)"))
        .isInstanceOf(SandboxException.class)
        .hasMessageContaining("PYTHON_3");
  }
}
