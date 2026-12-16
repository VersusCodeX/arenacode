package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.application.ProblemStatementSource.MatchProblem;
import java.util.List;
import java.util.UUID;

/**
 * Enunciado do problema da partida (issue #59): só exemplos públicos, sem casos privados nem tags.
 *
 * @param examples exemplos públicos, na ordem do problema
 */
public record MatchProblemResponse(
    UUID problemId,
    String title,
    String statement,
    String inputSpecification,
    String outputSpecification,
    String constraintsDescription,
    String difficulty,
    int timeLimitMs,
    int memoryLimitKb,
    List<ExampleResponse> examples) {

  public MatchProblemResponse {
    examples = List.copyOf(examples);
  }

  static MatchProblemResponse from(MatchProblem problem) {
    return new MatchProblemResponse(
        problem.problemId(),
        problem.title(),
        problem.statement(),
        problem.inputSpecification(),
        problem.outputSpecification(),
        problem.constraintsDescription(),
        problem.difficulty(),
        problem.timeLimitMs(),
        problem.memoryLimitKb(),
        problem.examples().stream()
            .map(example -> new ExampleResponse(example.input(), example.output()))
            .toList());
  }

  /** Exemplo público: entrada e saída esperada. */
  public record ExampleResponse(String input, String output) {}
}
