package com.arenacode.arenacode.submission.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExecutionResultAggregationTest {

  @Test
  void allPassingCasesShouldBeAccepted() {
    ExecutionResult result =
        ExecutionResult.of(
            List.of(
                outcome(1, Verdict.ACCEPTED, 120, 30_000),
                outcome(2, Verdict.ACCEPTED, 300, 25_000)));

    assertThat(result).isEqualTo(new ExecutionResult(Verdict.ACCEPTED, 2, 2, 300, 30_000));
  }

  @Test
  void verdictShouldBeTheFirstFailureByOrdinalAndEveryPassCounts() {
    ExecutionResult result =
        ExecutionResult.of(
            List.of(
                outcome(3, Verdict.WRONG_ANSWER, 100, 1),
                outcome(1, Verdict.ACCEPTED, 100, 1),
                outcome(2, Verdict.TIME_LIMIT_EXCEEDED, 3000, null),
                outcome(4, Verdict.ACCEPTED, 100, 1)));

    assertThat(result.verdict()).isEqualTo(Verdict.TIME_LIMIT_EXCEEDED);
    assertThat(result.testsTotal()).isEqualTo(4);
    assertThat(result.testsPassed()).isEqualTo(2);
    assertThat(result.executionMs()).isEqualTo(3000);
    assertThat(result.memoryKb()).isEqualTo(1);
  }

  @Test
  void unmeasuredMetricsShouldStayNull() {
    ExecutionResult result =
        ExecutionResult.of(List.of(outcome(1, Verdict.OUTPUT_LIMIT_EXCEEDED, null, null)));

    assertThat(result.executionMs()).isNull();
    assertThat(result.memoryKb()).isNull();
  }

  @Test
  void compilationErrorShouldRunNoCase() {
    assertThat(ExecutionResult.compilationError(5))
        .isEqualTo(new ExecutionResult(Verdict.COMPILATION_ERROR, 5, 0, null, null));
  }

  @Test
  void shouldRejectInvalidOutcomes() {
    assertThatThrownBy(() -> ExecutionResult.of(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> outcome(1, Verdict.COMPILATION_ERROR, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> outcome(0, Verdict.ACCEPTED, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> outcome(1, Verdict.ACCEPTED, -1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static TestCaseOutcome outcome(
      int ordinal, Verdict verdict, Integer executionMs, Integer memoryKb) {
    return new TestCaseOutcome(UUID.randomUUID(), ordinal, verdict, executionMs, memoryKb);
  }
}
