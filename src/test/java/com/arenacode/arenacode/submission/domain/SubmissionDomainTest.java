package com.arenacode.arenacode.submission.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class SubmissionDomainTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private static final String SOURCE = "class Main { public static void main(String[] a) {} }";

  private static Submission queued() {
    return Submission.submit(
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        ProgrammingLanguage.JAVA_21,
        SOURCE,
        "key-1",
        NOW);
  }

  private static Submission running() {
    Submission submission = queued();
    submission.claim(NOW.plusSeconds(1));
    return submission;
  }

  @Test
  void newSubmissionShouldBeQueued() {
    Submission submission = queued();

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.QUEUED);
    assertThat(submission.getSubmittedAt()).isEqualTo(NOW);
    assertThat(submission.getExecutionAttempts()).isZero();
    assertThat(submission.getEvaluatedAt()).isNull();
    assertThat(submission.getResult()).isNull();
    assertThat(submission.isTerminal()).isFalse();
  }

  @ParameterizedTest
  @EnumSource(value = ProgrammingLanguage.class, names = "JAVA_21", mode = EnumSource.Mode.EXCLUDE)
  void onlyJava21ShouldBeAcceptedInPhaseOne(ProgrammingLanguage language) {
    assertThat(ProgrammingLanguage.JAVA_21.isSupported()).isTrue();
    assertThatThrownBy(
            () ->
                Submission.submit(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    language,
                    SOURCE,
                    null,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldRejectBlankSource() {
    assertThatThrownBy(
            () ->
                Submission.submit(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    ProgrammingLanguage.JAVA_21,
                    "  \n",
                    null,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "has space", "acentuação", "tab\tkey"})
  void shouldRejectInvalidIdempotencyKey(String key) {
    assertThat(Submission.isValidIdempotencyKey(key)).isFalse();
  }

  @Test
  void idempotencyKeyShouldBeOptionalAndUpTo100VisibleAsciiCharacters() {
    assertThat(Submission.isValidIdempotencyKey(null)).isTrue();
    assertThat(Submission.isValidIdempotencyKey("3f6c-ok_KEY.1")).isTrue();
    assertThat(Submission.isValidIdempotencyKey("a".repeat(100))).isTrue();
    assertThat(Submission.isValidIdempotencyKey("a".repeat(101))).isFalse();
  }

  @Test
  void claimShouldMarkRunningAndCountTheAttempt() {
    Submission submission = running();

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.RUNNING);
    assertThat(submission.getClaimedAt()).isEqualTo(NOW.plusSeconds(1));
    assertThat(submission.getExecutionAttempts()).isOne();
  }

  @ParameterizedTest
  @EnumSource(Verdict.class)
  void everyVerdictShouldLeadToItsTerminalStatus(Verdict verdict) {
    Submission submission = running();
    int passed = verdict == Verdict.ACCEPTED ? 5 : 2;

    submission.complete(new ExecutionResult(verdict, 5, passed, 120, 40_000), NOW.plusSeconds(3));

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.valueOf(verdict.name()));
    assertThat(submission.isTerminal()).isTrue();
    assertThat(submission.getEvaluatedAt()).isEqualTo(NOW.plusSeconds(3));
    assertThat(submission.getResult().testsPassed()).isEqualTo(passed);
  }

  @Test
  void terminalSubmissionShouldNotChange() {
    Submission submission = running();
    submission.complete(new ExecutionResult(Verdict.WRONG_ANSWER, 5, 2, 120, 40_000), NOW);
    ExecutionResult accepted = new ExecutionResult(Verdict.ACCEPTED, 5, 5, 100, 40_000);

    assertThatThrownBy(() -> submission.claim(NOW))
        .isInstanceOf(InvalidSubmissionStateException.class);
    assertThatThrownBy(() -> submission.complete(accepted, NOW))
        .isInstanceOf(InvalidSubmissionStateException.class);
    assertThatThrownBy(() -> submission.failWithSystemError(NOW))
        .isInstanceOf(InvalidSubmissionStateException.class);
    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.WRONG_ANSWER);
  }

  @Test
  void onlyRunningSubmissionShouldReceiveAResult() {
    ExecutionResult result = new ExecutionResult(Verdict.ACCEPTED, 5, 5, 100, 40_000);

    assertThatThrownBy(() -> queued().complete(result, NOW))
        .isInstanceOf(InvalidSubmissionStateException.class);
  }

  @Test
  void systemErrorShouldEndWithoutResult() {
    Submission submission = running();

    submission.failWithSystemError(NOW.plusSeconds(60));

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.SYSTEM_ERROR);
    assertThat(submission.getResult()).isNull();
  }

  @Test
  void resultShouldBeConsistent() {
    assertThatThrownBy(() -> new ExecutionResult(Verdict.WRONG_ANSWER, 3, 4, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ExecutionResult(Verdict.ACCEPTED, 3, 2, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ExecutionResult(Verdict.ACCEPTED, 0, 0, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ExecutionResult(Verdict.RUNTIME_ERROR, 3, 0, -1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void releasedClaimShouldReturnToTheQueue() {
    Submission submission = running();

    submission.releaseClaim(3, NOW.plusSeconds(10));

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.QUEUED);
    assertThat(submission.getClaimedAt()).isNull();
    assertThat(submission.getExecutionAttempts()).isOne();
    assertThat(submission.getEvaluatedAt()).isNull();

    submission.claim(NOW.plusSeconds(20));
    assertThat(submission.getExecutionAttempts()).isEqualTo(2);
  }

  @Test
  void releaseOnTheLastAttemptShouldEndInSystemError() {
    Submission submission = running();
    submission.releaseClaim(2, NOW.plusSeconds(10));
    submission.claim(NOW.plusSeconds(20));

    submission.releaseClaim(2, NOW.plusSeconds(30));

    assertThat(submission.getStatus()).isEqualTo(SubmissionStatus.SYSTEM_ERROR);
    assertThat(submission.getEvaluatedAt()).isEqualTo(NOW.plusSeconds(30));
    assertThat(submission.getResult()).isNull();
  }

  @Test
  void onlyRunningSubmissionShouldBeReleased() {
    assertThatThrownBy(() -> queued().releaseClaim(3, NOW))
        .isInstanceOf(InvalidSubmissionStateException.class);
    assertThatThrownBy(() -> running().releaseClaim(0, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
