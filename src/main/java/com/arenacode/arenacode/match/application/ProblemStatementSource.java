package com.arenacode.arenacode.match.application;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Port de saída para o enunciado do problema de uma partida (issue #59), implementado sobre o
 * módulo problem. Só o que o jogador pode ver: nada de casos privados nem tags.
 */
public interface ProblemStatementSource {

  /** Enunciado do problema, em qualquer status do problema; vazio se ele não existe. */
  Optional<MatchProblem> statementOf(UUID problemId);

  /**
   * Enunciado para os jogadores e espectadores.
   *
   * @param difficulty {@code EASY}, {@code MEDIUM}, {@code HARD} ou {@code EXPERT}
   * @param examples exemplos públicos, na ordem do problema
   */
  record MatchProblem(
      UUID problemId,
      String title,
      String statement,
      String inputSpecification,
      String outputSpecification,
      String constraintsDescription,
      String difficulty,
      int timeLimitMs,
      int memoryLimitKb,
      List<Example> examples) {

    public MatchProblem {
      Objects.requireNonNull(problemId, "problemId must not be null");
      examples = List.copyOf(examples);
    }
  }

  /** Exemplo público: entrada e saída esperada. */
  record Example(String input, String output) {}
}
