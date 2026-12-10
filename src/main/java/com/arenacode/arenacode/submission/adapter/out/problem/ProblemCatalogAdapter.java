package com.arenacode.arenacode.submission.adapter.out.problem;

import com.arenacode.arenacode.problem.application.JudgeDataQuery;
import com.arenacode.arenacode.submission.application.JudgeTestCase;
import com.arenacode.arenacode.submission.application.ProblemCatalog;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa {@link ProblemCatalog} pela consulta pública do módulo problem. */
@Component
class ProblemCatalogAdapter implements ProblemCatalog {

  private final JudgeDataQuery judgeDataQuery;

  ProblemCatalogAdapter(JudgeDataQuery judgeDataQuery) {
    this.judgeDataQuery = judgeDataQuery;
  }

  @Override
  public Optional<JudgeData> findJudgeData(UUID problemId) {
    return judgeDataQuery
        .findJudgeData(problemId)
        .map(
            data ->
                new JudgeData(
                    new ResourceLimits(data.timeLimitMs(), data.memoryLimitKb()),
                    data.testCases().stream()
                        .map(
                            testCase ->
                                new JudgeTestCase(
                                    testCase.testCaseId(),
                                    testCase.ordinal(),
                                    testCase.input(),
                                    testCase.expectedOutput()))
                        .toList()));
  }
}
