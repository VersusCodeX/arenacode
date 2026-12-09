package com.arenacode.arenacode.problem.application;

import com.arenacode.arenacode.problem.adapter.out.persistence.ProblemRepository;
import com.arenacode.arenacode.problem.adapter.out.persistence.TestCaseRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta pública do módulo problem para o worker de submissão (issue #40): limites do problema e
 * todos os casos de teste habilitados, inclusive privados (RF04.3).
 *
 * <p>Casos privados nunca podem ser expostos ao cliente; quem usa esta consulta só os passa ao
 * sandbox e ao comparador de saída.
 */
@Service
public class JudgeDataQuery {

  private final ProblemRepository problemRepository;
  private final TestCaseRepository testCaseRepository;

  public JudgeDataQuery(
      ProblemRepository problemRepository, TestCaseRepository testCaseRepository) {
    this.problemRepository = problemRepository;
    this.testCaseRepository = testCaseRepository;
  }

  @Transactional(readOnly = true)
  public Optional<JudgeData> findJudgeData(UUID problemId) {
    return problemRepository
        .findById(problemId)
        .map(
            problem ->
                new JudgeData(
                    problem.getTimeLimitMs(),
                    problem.getMemoryLimitKb(),
                    testCaseRepository
                        .findByProblemIdAndEnabledTrueOrderByOrdinalAsc(problemId)
                        .stream()
                        .map(
                            testCase ->
                                new JudgeTestCaseData(
                                    testCase.getId(),
                                    testCase.getOrdinal(),
                                    testCase.getInput(),
                                    testCase.getExpectedOutput()))
                        .toList()));
  }

  /** Limites e casos habilitados, pela ordem. */
  public record JudgeData(int timeLimitMs, int memoryLimitKb, List<JudgeTestCaseData> testCases) {
    public JudgeData {
      testCases = List.copyOf(testCases);
    }
  }

  /** Caso de teste com entrada e saída esperada; nunca vai para logs. */
  public record JudgeTestCaseData(
      UUID testCaseId, int ordinal, String input, String expectedOutput) {
    public JudgeTestCaseData {
      Objects.requireNonNull(testCaseId, "testCaseId must not be null");
      Objects.requireNonNull(input, "input must not be null");
      Objects.requireNonNull(expectedOutput, "expectedOutput must not be null");
    }

    @Override
    public String toString() {
      return "JudgeTestCaseData[testCaseId=" + testCaseId + ", ordinal=" + ordinal + "]";
    }
  }
}
