package com.arenacode.arenacode.match.adapter.out.problem;

import com.arenacode.arenacode.match.application.ProblemStatementSource;
import com.arenacode.arenacode.problem.application.ProblemStatementQuery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa {@link ProblemStatementSource} pela interface pública do módulo problem. */
@Component
class ProblemStatementAdapter implements ProblemStatementSource {

  private final ProblemStatementQuery statementQuery;

  ProblemStatementAdapter(ProblemStatementQuery statementQuery) {
    this.statementQuery = statementQuery;
  }

  @Override
  public Optional<MatchProblem> statementOf(UUID problemId) {
    return statementQuery
        .findStatement(problemId)
        .map(
            found ->
                new MatchProblem(
                    found.problemId(),
                    found.title(),
                    found.statement(),
                    found.inputSpecification(),
                    found.outputSpecification(),
                    found.constraintsDescription(),
                    found.difficulty(),
                    found.timeLimitMs(),
                    found.memoryLimitKb(),
                    found.examples().stream()
                        .map(example -> new Example(example.input(), example.output()))
                        .toList()));
  }
}
