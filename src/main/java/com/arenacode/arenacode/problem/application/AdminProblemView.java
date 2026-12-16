package com.arenacode.arenacode.problem.application;

import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.ProblemStatus;
import com.arenacode.arenacode.problem.domain.Tag;
import com.arenacode.arenacode.problem.domain.TestCase;
import com.arenacode.arenacode.problem.domain.TestCaseVisibility;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Problema completo para a administração (issue #25), inclusive os casos de teste privados. Só
 * {@code ADMIN} e {@code MODERATOR} recebem esta visão; ela nunca vai a jogadores.
 */
public record AdminProblemView(
    UUID id,
    String slug,
    String title,
    String statement,
    String inputSpecification,
    String outputSpecification,
    String constraintsDescription,
    Difficulty difficulty,
    ProblemStatus status,
    int timeLimitMs,
    int memoryLimitKb,
    List<String> tags,
    List<TestCaseView> testCases,
    long version,
    UUID createdBy,
    Instant createdAt,
    Instant updatedAt,
    Instant publishedAt,
    Instant archivedAt) {

  public AdminProblemView {
    tags = List.copyOf(tags);
    testCases = List.copyOf(testCases);
  }

  static AdminProblemView of(Problem problem) {
    return new AdminProblemView(
        problem.getId(),
        problem.getSlug(),
        problem.getTitle(),
        problem.getStatement(),
        problem.getInputSpecification(),
        problem.getOutputSpecification(),
        problem.getConstraintsDescription(),
        problem.getDifficulty(),
        problem.getStatus(),
        problem.getTimeLimitMs(),
        problem.getMemoryLimitKb(),
        problem.getTags().stream().map(Tag::getName).sorted(Comparator.naturalOrder()).toList(),
        problem.getTestCases().stream().map(TestCaseView::of).toList(),
        problem.getVersion(),
        problem.getCreatedBy(),
        problem.getCreatedAt(),
        problem.getUpdatedAt(),
        problem.getPublishedAt(),
        problem.getArchivedAt());
  }

  /** Caso de teste, com entrada e saída esperada. */
  public record TestCaseView(
      UUID id,
      int ordinal,
      String input,
      String expectedOutput,
      TestCaseVisibility visibility,
      int weight,
      boolean enabled) {

    static TestCaseView of(TestCase testCase) {
      return new TestCaseView(
          testCase.getId(),
          testCase.getOrdinal(),
          testCase.getInput(),
          testCase.getExpectedOutput(),
          testCase.getVisibility(),
          testCase.getWeight(),
          testCase.isEnabled());
    }
  }

  /** Item da listagem: sem enunciado nem casos de teste. */
  public record Summary(
      UUID id,
      String slug,
      String title,
      Difficulty difficulty,
      ProblemStatus status,
      long version,
      Instant updatedAt,
      Instant publishedAt) {

    static Summary of(Problem problem) {
      return new Summary(
          problem.getId(),
          problem.getSlug(),
          problem.getTitle(),
          problem.getDifficulty(),
          problem.getStatus(),
          problem.getVersion(),
          problem.getUpdatedAt(),
          problem.getPublishedAt());
    }
  }

  /** Página da listagem, da mais recentemente alterada para a mais antiga. */
  public record Page(List<Summary> items, int page, int size, long totalItems, int totalPages) {
    public Page {
      items = List.copyOf(items);
    }
  }
}
