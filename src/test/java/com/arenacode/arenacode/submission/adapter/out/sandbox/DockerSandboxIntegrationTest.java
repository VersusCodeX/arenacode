package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.arenacode.arenacode.submission.application.CompilationOutcome;
import com.arenacode.arenacode.submission.application.JudgeRequest;
import com.arenacode.arenacode.submission.application.JudgeTestCase;
import com.arenacode.arenacode.submission.application.Judgement;
import com.arenacode.arenacode.submission.application.ResourceLimits;
import com.arenacode.arenacode.submission.application.RunOutcome;
import com.arenacode.arenacode.submission.application.SubmissionJudge;
import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.TestCaseOutcome;
import com.arenacode.arenacode.submission.domain.Verdict;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Sandbox com Docker real e a imagem {@code arenacode-sandbox-java21} (issue #39). Roda com {@code
 * ./gradlew sandboxTest}, que monta a imagem antes.
 */
@Tag("sandbox")
class DockerSandboxIntegrationTest {

  private static final ResourceLimits LIMITS = new ResourceLimits(1000, 65_536);

  private final DockerSandboxClient client =
      new DockerSandboxClient(SandboxTestProperties.java21(Map.of()));
  private final SubmissionJudge judge = new SubmissionJudge(client);

  @Test
  void correctSolutionShouldBeAcceptedOnEveryCase() {
    Judgement judgement =
        judge(
            """
            import java.util.Scanner;
            public class Main {
              public static void main(String[] args) {
                Scanner in = new Scanner(System.in);
                System.out.println(in.nextLong() + in.nextLong());
              }
            }
            """,
            testCase(1, "1 2\n", "3\n"),
            testCase(2, "-5 5\n", "0"),
            testCase(3, "1000000000 1000000000\n", "2000000000\n"));

    ExecutionResult result = judgement.result();
    assertThat(result.verdict()).isEqualTo(Verdict.ACCEPTED);
    assertThat(result.testsPassed()).isEqualTo(3);
    assertThat(result.executionMs()).isPositive();
    assertThat(result.memoryKb()).isPositive();
  }

  @Test
  void wrongAnswerShouldStillRunEveryCase() {
    Judgement judgement =
        judge(
            """
            public class Main {
              public static void main(String[] args) {
                System.out.println(3);
              }
            }
            """,
            testCase(1, "1 2\n", "3\n"),
            testCase(2, "2 2\n", "4\n"),
            testCase(3, "0 3\n", "3\n"));

    assertThat(judgement.testCases())
        .extracting(TestCaseOutcome::verdict)
        .containsExactly(Verdict.ACCEPTED, Verdict.WRONG_ANSWER, Verdict.ACCEPTED);
    assertThat(judgement.result().verdict()).isEqualTo(Verdict.WRONG_ANSWER);
    assertThat(judgement.result().testsPassed()).isEqualTo(2);
  }

  @Test
  void syntaxErrorShouldBeACompilationError() {
    Judgement judgement = judge("public class Main { int x = }", testCase(1, "", ""));

    assertThat(judgement.result().verdict()).isEqualTo(Verdict.COMPILATION_ERROR);
    assertThat(judgement.testCases()).isEmpty();
    assertThat(judgement.compilerOutput()).contains("Main.java").contains("error");
  }

  @Test
  void sourceWithoutMainClassInDefaultPackageShouldBeACompilationError() {
    CompilationOutcome noMain = client.compile(ProgrammingLanguage.JAVA_21, "class Solution { }");
    CompilationOutcome packaged =
        client.compile(
            ProgrammingLanguage.JAVA_21,
            "package app; public class Main { public static void main(String[] a) {} }");

    assertThat(noMain.succeeded()).isFalse();
    assertThat(noMain.diagnostics()).contains("expected a class named Main");
    assertThat(packaged.succeeded()).isFalse();
  }

  @Test
  void uncaughtExceptionShouldBeARuntimeError() {
    assertThat(verdictOf("throw new IllegalStateException(\"boom\");"))
        .isEqualTo(Verdict.RUNTIME_ERROR);
  }

  @Test
  void nonZeroExitShouldBeARuntimeError() {
    assertThat(verdictOf("System.out.println(\"ok\"); System.exit(3);"))
        .isEqualTo(Verdict.RUNTIME_ERROR);
  }

  @Test
  void infiniteLoopShouldExceedTheTimeLimit() {
    RunOutcome run = run("while (true) { }");

    assertThat(run.status()).isEqualTo(RunOutcome.Status.TIME_LIMIT_EXCEEDED);
    assertThat(run.executionMs()).isGreaterThanOrEqualTo(LIMITS.timeLimitMs());
  }

  @Test
  void excessiveAllocationShouldExceedTheMemoryLimit() {
    assertThat(
            verdictOf(
                "java.util.List<long[]> blocks = new java.util.ArrayList<>();"
                    + " while (true) blocks.add(new long[1 << 20]);"))
        .isEqualTo(Verdict.MEMORY_LIMIT_EXCEEDED);
  }

  @Test
  void forkBombShouldBeContainedByThePidLimit() {
    Verdict verdict =
        verdictOf("while (true) new ProcessBuilder(\"sh\", \"-c\", \"sleep 60\").start();");

    assertThat(verdict).isIn(Verdict.RUNTIME_ERROR, Verdict.TIME_LIMIT_EXCEEDED);
    assertThat(verdictOf("System.out.println(3);")).isEqualTo(Verdict.ACCEPTED);
  }

  @Test
  void threadBombShouldBeContainedByThePidLimit() {
    Verdict verdict =
        verdictOf(
            "while (true) new Thread(() -> { try { Thread.sleep(60_000); }"
                + " catch (InterruptedException e) { } }).start();");

    assertThat(verdict).isNotEqualTo(Verdict.ACCEPTED);
  }

  @Test
  void networkAccessShouldFail() {
    assertThat(
            verdictOf(
                "try (var socket = new java.net.Socket()) {"
                    + " socket.connect(new java.net.InetSocketAddress(\"1.1.1.1\", 80), 500); }"
                    + " System.out.println(3);"))
        .isEqualTo(Verdict.RUNTIME_ERROR);
  }

  @Test
  void writingOutsideTheWorkspaceShouldFail() {
    assertThat(
            verdictOf(
                "java.nio.file.Files.writeString(java.nio.file.Path.of(\"/opt/judge/run\"), \"x\");"
                    + " System.out.println(3);"))
        .isEqualTo(Verdict.RUNTIME_ERROR);
    assertThat(
            verdictOf(
                "java.nio.file.Files.writeString(java.nio.file.Path.of(\"/home/x\"), \"x\");"
                    + " System.out.println(3);"))
        .isEqualTo(Verdict.RUNTIME_ERROR);
  }

  @Test
  void expectedOutputShouldNeverReachTheContainer() {
    RunOutcome run =
        run(
            "try (var files = java.nio.file.Files.list(java.nio.file.Path.of(\"/sandbox\"))) {"
                + " files.map(p -> p.getFileName().toString()).sorted()"
                + ".forEach(System.out::println); }");

    assertThat(run.status()).isEqualTo(RunOutcome.Status.COMPLETED);
    assertThat(run.stdout().lines().toList()).containsExactly("input", "program.jar", "stderr");
  }

  @Test
  void hugeOutputShouldBeCutAtTheLimit() {
    long start = System.nanoTime();
    RunOutcome run =
        run(
            "var out = new java.io.PrintStream(new java.io.BufferedOutputStream(System.out));"
                + " for (long i = 0; ; i++) out.println(i);");

    assertThat(run.status()).isEqualTo(RunOutcome.Status.OUTPUT_LIMIT_EXCEEDED);
    assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(10_000);
  }

  @Test
  void hugeStderrShouldBeTruncatedWithoutBreakingTheRun() {
    assertThat(
            verdictOf(
                "for (int i = 0; i < 200_000; i++) System.err.println(\"noise \" + i);"
                    + " System.out.println(3);"))
        .isEqualTo(Verdict.ACCEPTED);
  }

  @Test
  void backgroundProcessShouldNotForgeTheReport() {
    RunOutcome run =
        run(
            "new ProcessBuilder(\"sh\", \"-c\","
                + " \"sleep 1; echo 'ARENACODE-RESULT exit=0 time_ms=1 memory_kb=1 timed_out=0"
                + " oom=0' >&2\").start(); System.exit(5);");

    assertThat(run.status()).isEqualTo(RunOutcome.Status.COMPLETED);
    assertThat(run.exitCode()).isEqualTo(5);
  }

  private Judgement judge(String source, JudgeTestCase... cases) {
    return judge.judge(
        new JudgeRequest(ProgrammingLanguage.JAVA_21, source, LIMITS, List.of(cases)));
  }

  /** Veredicto de um programa cujo {@code main} é {@code body}, num caso que espera "3". */
  private Verdict verdictOf(String body) {
    return judge(program(body), testCase(1, "", "3\n")).result().verdict();
  }

  private RunOutcome run(String body) {
    CompilationOutcome compiled = client.compile(ProgrammingLanguage.JAVA_21, program(body));
    assertThat(compiled.succeeded()).as(compiled.diagnostics()).isTrue();
    return client.run(ProgrammingLanguage.JAVA_21, compiled.program(), "", LIMITS);
  }

  private static String program(String body) {
    return "public class Main { public static void main(String[] args) throws Exception { "
        + body
        + " } }";
  }

  private static JudgeTestCase testCase(int ordinal, String input, String expected) {
    return new JudgeTestCase(UUID.randomUUID(), ordinal, input, expected);
  }
}
