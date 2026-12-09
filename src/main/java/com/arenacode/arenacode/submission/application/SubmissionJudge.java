package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.OutputComparator;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import com.arenacode.arenacode.submission.domain.Verdict;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Avalia uma submissão no sandbox (C4 "Execution Planner" e "Result Parser"): compila uma vez,
 * executa cada caso de teste habilitado num container próprio e compara a saída aqui, fora do
 * sandbox, para que a saída esperada dos casos privados nunca chegue ao código do usuário.
 *
 * <p>Todos os casos rodam, mesmo depois de uma falha (RF04.3), porque a regra de vitória usa o
 * número de testes passados.
 */
@Service
@Profile("worker")
public class SubmissionJudge {

  private final SandboxClient sandbox;

  public SubmissionJudge(SandboxClient sandbox) {
    this.sandbox = sandbox;
  }

  public Judgement judge(JudgeRequest request) {
    List<JudgeTestCase> testCases =
        request.testCases().stream()
            .sorted(Comparator.comparingInt(JudgeTestCase::ordinal))
            .toList();

    CompilationOutcome compilation = sandbox.compile(request.language(), request.sourceCode());
    if (!compilation.succeeded()) {
      return new Judgement(
          ExecutionResult.compilationError(testCases.size()), List.of(), compilation.diagnostics());
    }

    List<TestCaseOutcome> outcomes = new ArrayList<>(testCases.size());
    for (JudgeTestCase testCase : testCases) {
      RunOutcome run =
          sandbox.run(
              request.language(), compilation.program(), testCase.input(), request.limits());
      outcomes.add(
          new TestCaseOutcome(
              testCase.testCaseId(),
              testCase.ordinal(),
              verdictOf(run, testCase.expectedOutput()),
              run.executionMs(),
              run.memoryKb()));
    }
    return new Judgement(ExecutionResult.of(outcomes), outcomes, compilation.diagnostics());
  }

  static Verdict verdictOf(RunOutcome run, String expectedOutput) {
    return switch (run.status()) {
      case TIME_LIMIT_EXCEEDED -> Verdict.TIME_LIMIT_EXCEEDED;
      case MEMORY_LIMIT_EXCEEDED -> Verdict.MEMORY_LIMIT_EXCEEDED;
      case OUTPUT_LIMIT_EXCEEDED -> Verdict.OUTPUT_LIMIT_EXCEEDED;
      case COMPLETED -> {
        if (run.exitCode() != 0) {
          yield Verdict.RUNTIME_ERROR;
        }
        yield OutputComparator.matches(expectedOutput, run.stdout())
            ? Verdict.ACCEPTED
            : Verdict.WRONG_ANSWER;
      }
    };
  }
}
