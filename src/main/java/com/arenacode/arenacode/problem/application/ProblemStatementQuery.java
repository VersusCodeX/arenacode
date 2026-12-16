package com.arenacode.arenacode.problem.application;

import com.arenacode.arenacode.problem.adapter.out.persistence.ProblemRepository;
import com.arenacode.arenacode.problem.adapter.out.persistence.TestCaseRepository;
import com.arenacode.arenacode.problem.domain.TestCaseVisibility;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta pública do módulo problem para outros módulos: o enunciado que o jogador pode ver (issue
 * #59). Só exemplos públicos habilitados; nunca casos privados (RF02). Sem tags, que poderiam
 * entregar a técnica da solução.
 *
 * <p>Responde em qualquer status do problema: quem decide se o enunciado pode ser visto é quem
 * chama (a partida que já o sorteou continua com ele, mesmo arquivado).
 */
@Service
public class ProblemStatementQuery {

  private final ProblemRepository problemRepository;
  private final TestCaseRepository testCaseRepository;

  public ProblemStatementQuery(
      ProblemRepository problemRepository, TestCaseRepository testCaseRepository) {
    this.problemRepository = problemRepository;
    this.testCaseRepository = testCaseRepository;
  }

  @Transactional(readOnly = true)
  public Optional<ProblemStatement> findStatement(UUID problemId) {
    return problemRepository
        .findById(problemId)
        .map(
            problem ->
                new ProblemStatement(
                    problem.getId(),
                    problem.getTitle(),
                    problem.getStatement(),
                    problem.getInputSpecification(),
                    problem.getOutputSpecification(),
                    problem.getConstraintsDescription(),
                    problem.getDifficulty().name(),
                    problem.getTimeLimitMs(),
                    problem.getMemoryLimitKb(),
                    testCaseRepository
                        .findByProblemIdAndVisibilityAndEnabledTrueOrderByOrdinalAsc(
                            problemId, TestCaseVisibility.PUBLIC)
                        .stream()
                        .map(
                            testCase ->
                                new Example(testCase.getInput(), testCase.getExpectedOutput()))
                        .toList()));
  }

  /**
   * Enunciado para o jogador.
   *
   * @param difficulty {@code EASY}, {@code MEDIUM}, {@code HARD} ou {@code EXPERT}
   * @param examples casos públicos habilitados, na ordem do problema
   */
  public record ProblemStatement(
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

    public ProblemStatement {
      Objects.requireNonNull(problemId, "problemId must not be null");
      examples = List.copyOf(examples);
    }
  }

  /** Exemplo público: entrada e saída esperada. */
  public record Example(String input, String output) {}
}
