package com.arenacode.arenacode.problem;

import static org.assertj.core.api.Assertions.assertThat;

import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.Tag;
import com.arenacode.arenacode.problem.domain.TestCase;
import com.arenacode.arenacode.problem.domain.TestCaseVisibility;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Valida o formato do banco de problemas em {@code problems/} (issue #42) sem Docker: cada problema
 * precisa ser aceito pela API administrativa e publicável. A execução das soluções fica em {@code
 * ProblemSetSandboxTest} ({@code ./gradlew sandboxTest}).
 */
class ProblemSetStructureTest {

  static final Path PROBLEMS = Path.of("problems");

  private static final int MAX_TAGS = 20;
  private static final int MIN_PROBLEMS = 10;
  private static final String SLUG_PATTERN = "^[a-z0-9]+(-[a-z0-9]+)*$";

  private final ObjectMapper json = new ObjectMapper();

  @TestFactory
  Stream<DynamicTest> everyProblemShouldFollowTheFormat() throws IOException {
    List<Path> problems = problemDirectories();
    assertThat(problems)
        .as("problemas em %s (issue #42 pede ao menos %d)", PROBLEMS.toAbsolutePath(), MIN_PROBLEMS)
        .hasSizeGreaterThanOrEqualTo(MIN_PROBLEMS);
    return problems.stream()
        .map(dir -> DynamicTest.dynamicTest(dir.getFileName().toString(), () -> check(dir)));
  }

  static List<Path> problemDirectories() throws IOException {
    try (Stream<Path> entries = Files.list(PROBLEMS)) {
      return entries
          .filter(Files::isDirectory)
          .filter(dir -> Files.exists(dir.resolve("problem.json")))
          .sorted()
          .toList();
    }
  }

  private void check(Path dir) throws IOException {
    String directoryName = dir.getFileName().toString();
    JsonNode problem = json.readTree(dir.resolve("problem.json").toFile());

    String slug = text(problem, "slug");
    assertThat(slug).isEqualTo(directoryName).matches(SLUG_PATTERN);
    assertThat(slug.length()).isLessThanOrEqualTo(Problem.MAX_SLUG_LENGTH);
    assertThat(text(problem, "title"))
        .isNotBlank()
        .hasSizeLessThanOrEqualTo(Problem.MAX_TITLE_LENGTH);
    assertThat(Difficulty.valueOf(text(problem, "difficulty"))).isNotNull();
    assertThat(text(problem, "inputSpecification")).isNotBlank();
    assertThat(text(problem, "outputSpecification")).isNotBlank();
    assertThat(text(problem, "constraintsDescription")).isNotBlank();

    int timeLimit = problem.path("timeLimitMs").asInt(Problem.DEFAULT_TIME_LIMIT_MS);
    assertThat(timeLimit).isBetween(Problem.MIN_TIME_LIMIT_MS, Problem.MAX_TIME_LIMIT_MS);
    int memoryLimit = problem.path("memoryLimitKb").asInt(Problem.DEFAULT_MEMORY_LIMIT_KB);
    assertThat(memoryLimit).isBetween(Problem.MIN_MEMORY_LIMIT_KB, Problem.MAX_MEMORY_LIMIT_KB);

    List<String> tags = new ArrayList<>();
    problem.path("tags").forEach(tag -> tags.add(tag.asText()));
    assertThat(tags).hasSizeLessThanOrEqualTo(MAX_TAGS).doesNotHaveDuplicates();
    assertThat(tags)
        .allSatisfy(
            tag -> assertThat(tag).isNotBlank().hasSizeLessThanOrEqualTo(Tag.MAX_NAME_LENGTH));

    assertThat(Files.readString(dir.resolve("statement.md"), StandardCharsets.UTF_8)).isNotBlank();
    assertThat(Files.readString(dir.resolve("Main.java"))).contains("public class Main");
    assertThat(Files.readString(dir.resolve("Brute.java"))).contains("public class Main");

    checkTests(dir, problem.path("tests"));
  }

  private void checkTests(Path dir, JsonNode tests) throws IOException {
    assertThat(tests.isArray() && !tests.isEmpty()).as("tests não vazio").isTrue();
    Set<String> names = new HashSet<>();
    Set<TestCaseVisibility> visibilities = new HashSet<>();
    boolean anySmall = false;
    for (JsonNode test : tests) {
      String name = text(test, "name");
      assertThat(names.add(name)).as("nome de teste repetido: %s", name).isTrue();
      visibilities.add(TestCaseVisibility.valueOf(text(test, "visibility")));
      anySmall |= test.path("small").asBoolean(false);
      if (test.has("weight")) {
        assertThat(test.get("weight").asInt()).isBetween(TestCase.MIN_WEIGHT, TestCase.MAX_WEIGHT);
      }
      for (String extension : List.of(".in", ".out")) {
        Path file = dir.resolve("tests").resolve(name + extension);
        assertThat(file).as("arquivo do teste").exists();
        assertThat(Files.size(file)).isBetween(1L, (long) TestCase.MAX_CONTENT_BYTES);
      }
    }
    assertThat(visibilities)
        .as("publicar exige casos públicos e privados")
        .contains(TestCaseVisibility.PUBLIC, TestCaseVisibility.PRIVATE);
    assertThat(anySmall).as("ao menos um teste pequeno para a força bruta").isTrue();

    try (Stream<Path> files = Files.list(dir.resolve("tests"))) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .as("arquivos em tests/ sem entrada em problem.json")
          .allSatisfy(file -> assertThat(names).contains(file.substring(0, file.lastIndexOf('.'))));
    }
  }

  private static String text(JsonNode node, String field) {
    JsonNode value = node.get(field);
    assertThat(value).as("campo %s", field).isNotNull();
    return value.asText();
  }
}
