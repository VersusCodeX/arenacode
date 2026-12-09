package com.arenacode.arenacode.match.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Regra de vitória de requirements.md, RF03 ("Duração e regra de vitória"). */
class MatchOutcomeTest {

  private static final Instant START = Instant.parse("2026-12-09T12:00:00Z");
  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();

  private static Instant at(int minute) {
    return START.plusSeconds(minute * 60L);
  }

  private static PlayerStanding accepted(UUID user, int minute, int tests) {
    return new PlayerStanding(user, at(minute), tests, at(minute));
  }

  private static PlayerStanding passed(UUID user, int tests, int minute) {
    return new PlayerStanding(user, null, tests, at(minute));
  }

  @Test
  void onlyAcceptedSolutionShouldWin() {
    assertThat(MatchOutcome.decide(passed(alice, 9, 1), accepted(bob, 20, 10)))
        .isEqualTo(MatchOutcome.winner(bob));
  }

  @Test
  void earliestAcceptedSolutionShouldWin() {
    assertThat(MatchOutcome.decide(accepted(alice, 12, 10), accepted(bob, 11, 10)))
        .isEqualTo(MatchOutcome.winner(bob));
  }

  @Test
  void acceptedSolutionsAtTheSameInstantShouldDraw() {
    assertThat(MatchOutcome.decide(accepted(alice, 11, 10), accepted(bob, 11, 10)).isDraw())
        .isTrue();
  }

  @Test
  void onTimeoutMostPassedTestsShouldWin() {
    assertThat(MatchOutcome.decide(passed(alice, 7, 25), passed(bob, 4, 2)))
        .isEqualTo(MatchOutcome.winner(alice));
  }

  @Test
  void onTimeoutTieShouldGoToWhoReachedTheCountFirst() {
    assertThat(MatchOutcome.decide(passed(alice, 5, 20), passed(bob, 5, 8)))
        .isEqualTo(MatchOutcome.winner(bob));
  }

  @Test
  void onTimeoutTieAtTheSameInstantShouldDraw() {
    assertThat(MatchOutcome.decide(passed(alice, 5, 8), passed(bob, 5, 8)).isDraw()).isTrue();
  }

  @Test
  void onTimeoutWithoutPassedTestsShouldDraw() {
    MatchOutcome outcome =
        MatchOutcome.decide(PlayerStanding.none(alice), PlayerStanding.none(bob));

    assertThat(outcome.isDraw()).isTrue();
    assertThat(outcome.winnerUserId()).isEmpty();
  }

  @Test
  void anyPassedTestShouldBeatNone() {
    assertThat(MatchOutcome.decide(PlayerStanding.none(alice), passed(bob, 1, 29)))
        .isEqualTo(MatchOutcome.winner(bob));
  }

  @Test
  void shouldRejectStandingsOfTheSamePlayer() {
    assertThatThrownBy(
            () -> MatchOutcome.decide(PlayerStanding.none(alice), PlayerStanding.none(alice)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void standingShouldRequireTimeOfBestCountOnlyWhenTestsPassed() {
    assertThatThrownBy(() -> new PlayerStanding(alice, null, 3, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PlayerStanding(alice, null, 0, at(1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PlayerStanding(alice, null, -1, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
