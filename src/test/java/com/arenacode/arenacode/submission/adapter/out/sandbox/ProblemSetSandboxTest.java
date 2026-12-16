package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.submission.application.JudgeRequest;
import com.arenacode.arenacode.submission.application.JudgeTestCase;
import com.arenacode.arenacode.submission.application.Judgement;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import com.arenacode.arenacode.submission.application.SubmissionJudge;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import com.arenacode.arenacode.submission.domain.Verdict;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Roda as soluções do banco de problemas (issue #42) no sandbox real, com os limites do problema: a
 * referência ({@code Main.java}) tem de ser aceita em todos os casos e a força bruta ({@code
 * Brute.java}) nos casos marcados como {@code small}. Roda com {@code ./gradlew sandboxTest}.
 */
@Tag("sandbox")
class ProblemSetSandboxTest {

  private static final Path PROBLEMS = Path.of("problems");

  private final ObjectMapper json = new ObjectMapper();
  private final SubmissionJudge judge =
      new SubmissionJudge(new DockerSandboxClient(SandboxTestProperties.java21(Map.of())));

  @TestFactory
  Stream<DynamicNode> solutionsShouldBeAcceptedBySandbox() throws IOException {
    List<DynamicNode> nodes = new ArrayList<>();
    try (Stream<Path> entries = Files.list(PROBLEMS)) {
      for (Path dir :
          entries.filter(dir -> Files.exists(dir.resolve("problem.json"))).sorted().toList()) {
        nodes.add(
            DynamicContainer.dynamicContainer(
                dir.getFileName().toString(),
                Stream.of(
                    DynamicTest.dynamicTest("Main.java em todos os casos", () -> run(dir, false)),
                    DynamicTest.dynamicTest(
                        "Brute.java nos casos pequenos", () -> run(dir, true)))));
      }
    }
    assertThat(nodes).isNotEmpty();
    return nodes.stream();
  }

  private void run(Path dir, boolean brute) throws IOException {
    JsonNode problem = json.readTree(dir.resolve("problem.json").toFile());
    List<JudgeTestCase> testCases = new ArrayList<>();
    for (JsonNode test : problem.get("tests")) {
      if (brute && !test.path("small").asBoolean(false)) {
        continue;
      }
      String name = test.get("name").asText();
      testCases.add(
          new JudgeTestCase(
              UUID.randomUUID(),
              testCases.size() + 1,
              read(dir.resolve("tests").resolve(name + ".in")),
              read(dir.resolve("tests").resolve(name + ".out"))));
    }
    ResourceLimits limits =
        new ResourceLimits(
            problem.path("timeLimitMs").asInt(Problem.DEFAULT_TIME_LIMIT_MS),
            problem.path("memoryLimitKb").asInt(Problem.DEFAULT_MEMORY_LIMIT_KB));
    String source = read(dir.resolve(brute ? "Brute.java" : "Main.java"));

    Judgement judgement =
        judge.judge(new JudgeRequest(ProgrammingLanguage.JAVA_21, source, limits, testCases));

    assertThat(judgement.testCases())
        .as("veredicto por caso")
        .extracting(TestCaseOutcome::verdict)
        .containsOnly(Verdict.ACCEPTED);
    assertThat(judgement.result().verdict()).isEqualTo(Verdict.ACCEPTED);
    assertThat(judgement.result().testsPassed()).isEqualTo(testCases.size());
  }

  private static String read(Path file) throws IOException {
    return Files.readString(file, StandardCharsets.UTF_8);
  }
}
