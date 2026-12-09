package com.arenacode.arenacode.match.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Início com "pronto", fim do tempo e expiração de salas paradas. */
class MatchLifecycleDomainTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private static final Duration WAITING_TIMEOUT = Duration.ofHours(24);
  private static final Duration READY_TIMEOUT = Duration.ofMinutes(5);
  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();

  private Match newMatch() {
    Match match =
        Match.create(UUID.randomUUID(), MatchVisibility.PUBLIC, Match.DEFAULT_DURATION, alice, NOW);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    return match;
  }

  private Match readyMatch(Instant secondJoin) {
    Match match = newMatch();
    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, secondJoin);
    return match;
  }

  private Match activeMatch() {
    Match match = readyMatch(NOW);
    match.confirmReady(alice, NOW);
    match.confirmReady(bob, NOW);
    return match;
  }

  @Test
  void shouldStartOnlyWhenBothPlayersAreReady() {
    Match match = readyMatch(NOW);

    match.confirmReady(alice, NOW.plusSeconds(10));
    assertThat(match.getStatus()).isEqualTo(MatchStatus.READY);
    assertThat(match.getStartedAt()).isNull();

    match.confirmReady(bob, NOW.plusSeconds(20));
    assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    assertThat(match.getStartedAt()).isEqualTo(NOW.plusSeconds(20));
    assertThat(match.endsAt()).contains(NOW.plusSeconds(20).plus(Match.DEFAULT_DURATION));
  }

  @Test
  void repeatedReadyShouldKeepTheFirstConfirmation() {
    Match match = readyMatch(NOW);

    match.confirmReady(alice, NOW.plusSeconds(10));
    match.confirmReady(alice, NOW.plusSeconds(30));

    assertThat(match.findPlayer(alice).orElseThrow().getReadyAt()).isEqualTo(NOW.plusSeconds(10));
    assertThat(match.getStatus()).isEqualTo(MatchStatus.READY);
  }

  @Test
  void readyShouldRequireFullRoomAndPlayer() {
    assertThatThrownBy(() -> newMatch().confirmReady(alice, NOW))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> readyMatch(NOW).confirmReady(UUID.randomUUID(), NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> activeMatch().confirmReady(alice, NOW))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void timeShouldBeUpExactlyAtTheEnd() {
    Match match = activeMatch();
    Instant end = NOW.plus(Match.DEFAULT_DURATION);

    assertThat(match.isTimeUp(end.minusMillis(1))).isFalse();
    assertThat(match.isTimeUp(end)).isTrue();

    match.beginFinishing();
    assertThat(match.isTimeUp(end)).isFalse();
  }

  @Test
  void waitingRoomShouldBeStaleAfterWaitingTimeout() {
    Match match = newMatch();

    assertThat(
            match.isStale(
                NOW.plus(WAITING_TIMEOUT).minusSeconds(1), WAITING_TIMEOUT, READY_TIMEOUT))
        .isFalse();
    assertThat(match.isStale(NOW.plus(WAITING_TIMEOUT), WAITING_TIMEOUT, READY_TIMEOUT)).isTrue();
  }

  @Test
  void fullRoomShouldBeStaleWhenPlayersDoNotConfirmInTime() {
    Instant full = NOW.plusSeconds(3600);
    Match match = readyMatch(full);

    assertThat(match.fullSince()).contains(full);
    assertThat(
            match.isStale(full.plus(READY_TIMEOUT).minusSeconds(1), WAITING_TIMEOUT, READY_TIMEOUT))
        .isFalse();
    assertThat(match.isStale(full.plus(READY_TIMEOUT), WAITING_TIMEOUT, READY_TIMEOUT)).isTrue();
  }

  @Test
  void startedMatchShouldNeverBeStale() {
    assertThat(activeMatch().isStale(NOW.plus(Duration.ofDays(2)), WAITING_TIMEOUT, READY_TIMEOUT))
        .isFalse();
  }

  @Test
  void shouldFinishWithDecidedOutcome() {
    Match won = activeMatch();
    won.beginFinishing();
    won.finishWith(MatchOutcome.winner(bob), NOW.plusSeconds(600));

    assertThat(won.getStatus()).isEqualTo(MatchStatus.FINISHED);
    assertThat(won.findPlayer(bob).orElseThrow().getResult()).isEqualTo(MatchPlayerResult.WIN);
    assertThat(won.findPlayer(alice).orElseThrow().getResult()).isEqualTo(MatchPlayerResult.LOSS);

    Match drawn = activeMatch();
    drawn.beginFinishing();
    drawn.finishWith(MatchOutcome.draw(), NOW.plusSeconds(1800));

    assertThat(drawn.getPlayers())
        .extracting(MatchPlayer::getResult)
        .containsOnly(MatchPlayerResult.DRAW);
  }
}
