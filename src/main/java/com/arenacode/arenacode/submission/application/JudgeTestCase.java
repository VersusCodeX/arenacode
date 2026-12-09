package com.arenacode.arenacode.submission.application;

import java.util.Objects;
import java.util.UUID;

/** Caso de teste habilitado do problema, inclusive privado. Nunca vai para logs nem eventos. */
public record JudgeTestCase(UUID testCaseId, int ordinal, String input, String expectedOutput) {

  public JudgeTestCase {
    Objects.requireNonNull(testCaseId, "testCaseId must not be null");
    Objects.requireNonNull(input, "input must not be null");
    Objects.requireNonNull(expectedOutput, "expectedOutput must not be null");
  }

  @Override
  public String toString() {
    return "JudgeTestCase[testCaseId=" + testCaseId + ", ordinal=" + ordinal + "]";
  }
}
