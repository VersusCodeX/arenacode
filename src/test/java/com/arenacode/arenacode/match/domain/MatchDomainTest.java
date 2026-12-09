package com.arenacode.arenacode.match.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchDomainTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private static final UUID PROBLEM = UUID.randomUUID();
  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();

  private Match newMatch() {
    return Match.create(PROBLEM, MatchVisibility.PRIVATE, Match.DEFAULT_DURATION, alice, NOW);
  }

  private Match readyMatch() {
    Match match = newMatch();
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);
    match.addPlayer(bob, PlayerSide.PLAYER_TWO, 1000, NOW);
    return match;
  }

  private Match activeMatch() {
    Match match = readyMatch();
    match.start(NOW);
    return match;
  }

  private Match finishingMatch() {
    Match match = activeMatch();
    match.beginFinishing();
    return match;
  }

  @Test
  void shouldCreateMatchWaitingForPlayers() {
    Match match = newMatch();

    assertThat(match.getId()).isNotNull();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.WAITING_FOR_PLAYERS);
    assertThat(match.getDuration()).isEqualTo(Duration.ofMinutes(30));
    assertThat(match.getPlayers()).isEmpty();
    assertThat(match.getVersion()).isNull();
    assertThat(match.isJoinable()).isTrue();
    assertThat(match.endsAt()).isEmpty();
  }

  @Test
  void shouldRejectDurationOutsideBounds() {
    assertThatThrownBy(
            () -> Match.create(PROBLEM, MatchVisibility.PUBLIC, Duration.ofSeconds(59), null, NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                Match.create(
                    PROBLEM, MatchVisibility.PUBLIC, Duration.ofHours(3).plusSeconds(1), null, NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                Match.create(PROBLEM, MatchVisibility.PUBLIC, Duration.ofMillis(90_500), null, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldStayWaitingWithOnePlayer() {
    Match match = newMatch();

    MatchPlayer player = match.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);

    assertThat(match.getStatus()).isEqualTo(MatchStatus.WAITING_FOR_PLAYERS);
    assertThat(player.getResult()).isEqualTo(MatchPlayerResult.PENDING);
    assertThat(match.hasPlayer(alice)).isTrue();
  }

  @Test
  void shouldBecomeReadyWhenSecondPlayerJoins() {
    Match match = readyMatch();

    assertThat(match.getStatus()).isEqualTo(MatchStatus.READY);
    assertThat(match.isJoinable()).isFalse();
    assertThat(match.getPlayers())
        .extracting(MatchPlayer::getSide)
        .containsExactly(PlayerSide.PLAYER_ONE, PlayerSide.PLAYER_TWO);
  }

  @Test
  void shouldRejectSameUserTwice() {
    Match match = newMatch();
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);

    assertThatThrownBy(() -> match.addPlayer(alice, PlayerSide.PLAYER_TWO, 1000, NOW))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already joined");
  }

  @Test
  void shouldRejectTakenSide() {
    Match match = newMatch();
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);

    assertThatThrownBy(() -> match.addPlayer(bob, PlayerSide.PLAYER_ONE, 1000, NOW))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already taken");
  }

  @Test
  void shouldRejectThirdPlayer() {
    Match match = readyMatch();

    assertThatThrownBy(() -> match.addPlayer(UUID.randomUUID(), PlayerSide.PLAYER_ONE, 1000, NOW))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("not accepting players");
  }

  @Test
  void shouldRejectNegativeRating() {
    Match match = newMatch();

    assertThatThrownBy(() -> match.addPlayer(alice, PlayerSide.PLAYER_ONE, -1, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void shouldStartReadyMatch() {
    Match match = activeMatch();

    assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    assertThat(match.isActive()).isTrue();
    assertThat(match.getStartedAt()).isEqualTo(NOW);
    assertThat(match.endsAt()).contains(NOW.plus(Duration.ofMinutes(30)));
  }

  @Test
  void shouldNotStartWithoutTwoPlayers() {
    Match match = newMatch();
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);

    assertThatThrownBy(() -> match.start(NOW))
        .isInstanceOf(InvalidMatchStateTransitionException.class);
    assertThat(match.getStartedAt()).isNull();
  }

  @Test
  void shouldFinishWithWinner() {
    Match match = finishingMatch();
    Instant end = NOW.plusSeconds(600);

    match.finishWithWinner(bob, end);

    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHED);
    assertThat(match.getFinishedAt()).isEqualTo(end);
    assertThat(match.findPlayer(bob))
        .get()
        .extracting(MatchPlayer::getResult)
        .isEqualTo(MatchPlayerResult.WIN);
    assertThat(match.findPlayer(alice))
        .get()
        .extracting(MatchPlayer::getResult)
        .isEqualTo(MatchPlayerResult.LOSS);
  }

  @Test
  void shouldFinishAsDraw() {
    Match match = finishingMatch();

    match.finishAsDraw(NOW.plusSeconds(1800));

    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHED);
    assertThat(match.getPlayers())
        .extracting(MatchPlayer::getResult)
        .containsOnly(MatchPlayerResult.DRAW);
  }

  @Test
  void shouldRejectWinnerOutsideMatch() {
    Match match = finishingMatch();

    assertThatThrownBy(() -> match.finishWithWinner(UUID.randomUUID(), NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHING);
  }

  @Test
  void shouldNotFinishActiveMatchWithoutFinishingStep() {
    Match match = activeMatch();

    assertThatThrownBy(() -> match.finishAsDraw(NOW))
        .isInstanceOf(InvalidMatchStateTransitionException.class);
    assertThat(match.getPlayers())
        .extracting(MatchPlayer::getResult)
        .containsOnly(MatchPlayerResult.PENDING);
  }

  @Test
  void shouldCancelBeforeOrDuringMatch() {
    Match waiting = newMatch();
    Match active = activeMatch();

    waiting.cancel(NOW);
    active.cancel(NOW);

    assertThat(waiting.getStatus()).isEqualTo(MatchStatus.CANCELLED);
    assertThat(active.getStatus()).isEqualTo(MatchStatus.CANCELLED);
    assertThat(active.getFinishedAt()).isEqualTo(NOW);
  }

  @Test
  void shouldExpireOnlyMatchesThatNeverStarted() {
    Match ready = readyMatch();
    Match active = activeMatch();

    ready.expire(NOW);

    assertThat(ready.getStatus()).isEqualTo(MatchStatus.EXPIRED);
    assertThatThrownBy(() -> active.expire(NOW))
        .isInstanceOf(InvalidMatchStateTransitionException.class);
  }

  @Test
  void shouldRejectAnyTransitionFromTerminalState() {
    Match match = finishingMatch();
    match.finishAsDraw(NOW);

    assertThatThrownBy(() -> match.cancel(NOW))
        .isInstanceOf(InvalidMatchStateTransitionException.class);
    assertThatThrownBy(match::beginFinishing)
        .isInstanceOf(InvalidMatchStateTransitionException.class);
    assertThatThrownBy(() -> match.start(NOW))
        .isInstanceOf(InvalidMatchStateTransitionException.class);
    assertThatThrownBy(() -> match.addPlayer(UUID.randomUUID(), PlayerSide.PLAYER_ONE, 0, NOW))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void shouldNotExposeMutablePlayerList() {
    Match match = readyMatch();

    assertThatThrownBy(() -> match.getPlayers().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
