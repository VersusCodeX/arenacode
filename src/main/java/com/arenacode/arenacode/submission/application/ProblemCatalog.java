package com.arenacode.arenacode.submission.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta para os dados de avaliação do problema, implementada sobre o módulo problem. */
public interface ProblemCatalog {

  /** Limites e casos de teste habilitados, pela ordem; vazio se o problema não existe mais. */
  Optional<JudgeData> findJudgeData(UUID problemId);

  record JudgeData(ResourceLimits limits, List<JudgeTestCase> testCases) {
    public JudgeData {
      testCases = List.copyOf(testCases);
    }
  }
}
