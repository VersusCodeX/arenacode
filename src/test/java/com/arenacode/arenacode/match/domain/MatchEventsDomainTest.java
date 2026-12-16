package com.arenacode.arenacode.match.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchEventsDomainTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();
  private final UUID problemId = UUID.randomUUID();

  @Test
  void eachLifecycleStepShouldRecordTheNextSequence() {
    Match match =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, NOW.plusSeconds(1));
    match.confirmReady(alice, NOW.plusSeconds(2));
    match.confirmReady(alice, NOW.plusSeconds(3));
    match.confirmReady(bob, NOW.plusSeconds(4));
    match.recordSubmissionReceived(bob, NOW.plusSeconds(30));
    match.recordSubmissionEvaluated(
        bob, "WRONG_ANSWER", 2, 5, NOW.plusSeconds(30), NOW.plusSeconds(60));
    match.beginFinishing();
    match.finishWithWinner(bob, NOW.plusSeconds(120));

    List<MatchEvent> events = match.pullPendingEvents();

    assertThat(events)
        .extracting(MatchEvent::sequence, MatchEvent::type, MatchEvent::actorUserId)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(1L, MatchEventType.PLAYER_JOINED, alice),
            org.assertj.core.groups.Tuple.tuple(2L, MatchEventType.PLAYER_JOINED, bob),
            org.assertj.core.groups.Tuple.tuple(3L, MatchEventType.PLAYER_READY, alice),
            org.assertj.core.groups.Tuple.tuple(4L, MatchEventType.PLAYER_READY, bob),
            org.assertj.core.groups.Tuple.tuple(5L, MatchEventType.MATCH_STARTED, null),
            org.assertj.core.groups.Tuple.tuple(6L, MatchEventType.SUBMISSION_RECEIVED, bob),
            org.assertj.core.groups.Tuple.tuple(7L, MatchEventType.SUBMISSION_EVALUATED, bob),
            org.assertj.core.groups.Tuple.tuple(8L, MatchEventType.MATCH_FINISHED, null));
    assertThat(match.getLastEventSequence()).isEqualTo(8);
    assertThat(events.get(4).payload())
        .isEqualTo(
            new MatchEventPayload.MatchStarted(
                problemId, NOW.plusSeconds(4), NOW.plusSeconds(4).plus(Duration.ofMinutes(30))));
    assertThat(events.get(5).payload()).isEqualTo(new MatchEventPayload.SubmissionReceived(bob));
    assertThat(events.get(5).occurredAt()).isEqualTo(NOW.plusSeconds(30));
    assertThat(events.get(6).payload())
        .isEqualTo(
            new MatchEventPayload.SubmissionEvaluated(
                bob, "WRONG_ANSWER", 2, 5, NOW.plusSeconds(30)));
    assertThat(events.get(7).payload())
        .isEqualTo(
            new MatchEventPayload.MatchFinished(
                List.of(
                    new MatchEventPayload.MatchFinished.PlayerOutcome(
                        alice, MatchPlayerResult.LOSS),
                    new MatchEventPayload.MatchFinished.PlayerOutcome(
                        bob, MatchPlayerResult.WIN))));
  }

  @Test
  void pullingShouldForgetDeliveredEventsButKeepTheSequence() {
    Match match =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    assertThat(match.pullPendingEvents()).hasSize(1);

    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, NOW);

    assertThat(match.pullPendingEvents()).extracting(MatchEvent::sequence).containsExactly(2L);
    assertThat(match.pullPendingEvents()).isEmpty();
  }

  @Test
  void restoredMatchShouldContinueFromItsLastSequence() {
    Match match =
        Match.restore(
            UUID.randomUUID(),
            problemId,
            MatchVisibility.PRIVATE,
            MatchStatus.WAITING_FOR_PLAYERS,
            Duration.ofMinutes(30),
            alice,
            NOW,
            null,
            null,
            3L,
            1,
            List.of(
                MatchPlayer.restore(
                    alice,
                    PlayerSide.PLAYER_ONE,
                    null,
                    null,
                    MatchPlayerResult.PENDING,
                    NOW,
                    null)));

    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, NOW);

    assertThat(match.pullPendingEvents()).extracting(MatchEvent::sequence).containsExactly(2L);
  }

  @Test
  void expirationShouldSayWhyTheRoomExpired() {
    Match waiting =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    waiting.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    waiting.expire(NOW.plusSeconds(10));

    Match full =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    full.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    full.addPlayer(bob, PlayerSide.PLAYER_TWO, null, NOW);
    full.expire(NOW.plusSeconds(10));

    assertThat(waiting.pullPendingEvents().getLast().payload())
        .isEqualTo(
            new MatchEventPayload.MatchExpired(MatchEventPayload.MatchExpired.Reason.NO_OPPONENT));
    assertThat(full.pullPendingEvents().getLast().payload())
        .isEqualTo(
            new MatchEventPayload.MatchExpired(MatchEventPayload.MatchExpired.Reason.NOT_READY));
  }

  @Test
  void submissionResultShouldOnlyBeRecordedForPlayersWithValidCounts() {
    Match match =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);

    assertThatThrownBy(() -> match.recordSubmissionEvaluated(bob, "ACCEPTED", 1, 1, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> match.recordSubmissionEvaluated(alice, "WRONG_ANSWER", 3, 2, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void receivedSubmissionShouldOnlyBeRecordedForPlayersOfAnActiveMatch() {
    Match match =
        Match.create(problemId, MatchVisibility.PUBLIC, Duration.ofMinutes(30), alice, NOW);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, NOW);
    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, NOW);

    assertThatThrownBy(() -> match.recordSubmissionReceived(alice, NOW))
        .isInstanceOf(IllegalStateException.class);

    match.confirmReady(alice, NOW);
    match.confirmReady(bob, NOW);
    assertThatThrownBy(() -> match.recordSubmissionReceived(UUID.randomUUID(), NOW))
        .isInstanceOf(IllegalArgumentException.class);

    match.beginFinishing();
    assertThatThrownBy(() -> match.recordSubmissionReceived(alice, NOW))
        .isInstanceOf(IllegalStateException.class);
  }
}
