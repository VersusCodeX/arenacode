package com.arenacode.arenacode.submission.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import com.arenacode.arenacode.submission.domain.Verdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubmissionJudgeTest {

  private static final ResourceLimits LIMITS = new ResourceLimits(1000, 65_536);
  private static final CompiledProgram PROGRAM = new CompiledProgram(new byte[] {1, 2, 3});

  @Test
  void shouldRunEveryCaseInOrderAndMapEachVerdict() {
    FakeSandbox sandbox =
        new FakeSandbox(
            CompilationOutcome.succeeded(PROGRAM, ""),
            Map.of(
                "in-1", RunOutcome.completed(0, "3\n", 100, 20_000),
                "in-2", RunOutcome.completed(0, "wrong\n", 110, 20_000),
                "in-3", RunOutcome.completed(1, "", 50, 20_000),
                "in-4", RunOutcome.stopped(RunOutcome.Status.TIME_LIMIT_EXCEEDED, 2000, null),
                "in-5", RunOutcome.stopped(RunOutcome.Status.MEMORY_LIMIT_EXCEEDED, 80, 90_000),
                "in-6", RunOutcome.stopped(RunOutcome.Status.OUTPUT_LIMIT_EXCEEDED, null, null)));
    List<JudgeTestCase> cases = new ArrayList<>();
    for (int ordinal = 6; ordinal >= 1; ordinal--) {
      cases.add(new JudgeTestCase(UUID.randomUUID(), ordinal, "in-" + ordinal, "3"));
    }

    Judgement judgement = new SubmissionJudge(sandbox).judge(request(cases));

    assertThat(sandbox.inputs).containsExactly("in-1", "in-2", "in-3", "in-4", "in-5", "in-6");
    assertThat(judgement.testCases())
        .extracting(TestCaseOutcome::verdict)
        .containsExactly(
            Verdict.ACCEPTED,
            Verdict.WRONG_ANSWER,
            Verdict.RUNTIME_ERROR,
            Verdict.TIME_LIMIT_EXCEEDED,
            Verdict.MEMORY_LIMIT_EXCEEDED,
            Verdict.OUTPUT_LIMIT_EXCEEDED);
    assertThat(judgement.result())
        .isEqualTo(new ExecutionResult(Verdict.WRONG_ANSWER, 6, 1, 2000, 90_000));
  }

  @Test
  void compilationErrorShouldRunNoCase() {
    FakeSandbox sandbox =
        new FakeSandbox(CompilationOutcome.failed("Main.java:1: error: ';' expected"), Map.of());

    Judgement judgement =
        new SubmissionJudge(sandbox)
            .judge(request(List.of(new JudgeTestCase(UUID.randomUUID(), 1, "in", "out"))));

    assertThat(sandbox.inputs).isEmpty();
    assertThat(judgement.result()).isEqualTo(ExecutionResult.compilationError(1));
    assertThat(judgement.testCases()).isEmpty();
    assertThat(judgement.compilerOutput()).contains("';' expected");
  }

  @Test
  void sandboxFailureShouldPropagate() {
    SandboxClient broken =
        new FakeSandbox(CompilationOutcome.succeeded(PROGRAM, ""), Map.of()) {
          @Override
          public RunOutcome run(
              ProgrammingLanguage language,
              CompiledProgram program,
              String input,
              ResourceLimits limits) {
            throw new SandboxException("docker unavailable");
          }
        };

    assertThatThrownBy(
            () ->
                new SubmissionJudge(broken)
                    .judge(request(List.of(new JudgeTestCase(UUID.randomUUID(), 1, "in", "out")))))
        .isInstanceOf(SandboxException.class);
  }

  @Test
  void requestsShouldNotLeakSourceOrTestDataInToString() {
    JudgeRequest request =
        new JudgeRequest(
            ProgrammingLanguage.JAVA_21,
            "class Main { /* secret-source */ }",
            LIMITS,
            List.of(new JudgeTestCase(UUID.randomUUID(), 1, "secret-input", "secret-expected")));

    assertThat(request.toString())
        .doesNotContain("secret-source", "secret-input", "secret-expected");
    assertThat(RunOutcome.completed(0, "secret-output", 1, 1).toString())
        .doesNotContain("secret-output");
  }

  private static JudgeRequest request(List<JudgeTestCase> cases) {
    return new JudgeRequest(ProgrammingLanguage.JAVA_21, "class Main {}", LIMITS, cases);
  }

  private static class FakeSandbox implements SandboxClient {

    private final CompilationOutcome compilation;
    private final Map<String, RunOutcome> runs;
    final List<String> inputs = new ArrayList<>();

    FakeSandbox(CompilationOutcome compilation, Map<String, RunOutcome> runs) {
      this.compilation = compilation;
      this.runs = runs;
    }

    @Override
    public CompilationOutcome compile(ProgrammingLanguage language, String sourceCode) {
      return compilation;
    }

    @Override
    public RunOutcome run(
        ProgrammingLanguage language,
        CompiledProgram program,
        String input,
        ResourceLimits limits) {
      inputs.add(input);
      return runs.get(input);
    }
  }
}
