package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arenacode.arenacode.submission.application.SandboxException;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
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

  @Test
  void languageWithoutImageShouldFail() {
    DockerSandboxClient client = new DockerSandboxClient(SandboxTestProperties.java21(Map.of()));

    assertThatThrownBy(() -> client.compile(ProgrammingLanguage.PYTHON_3, "print(1)"))
        .isInstanceOf(SandboxException.class)
        .hasMessageContaining("PYTHON_3");
  }
}
