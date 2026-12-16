package com.arenacode.arenacode.match.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchEventPayload;
import com.arenacode.arenacode.match.domain.MatchEventType;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerSide;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Encerramento pela regra de vitória, com o desempenho vindo do port de submissões. */
class MatchLifecycleServiceTest {

  private static final Instant START = Instant.parse("2026-12-09T12:00:00Z");
  private static final Instant NOW = START.plusSeconds(600);
  private static final Instant SUBMITTED_AT = START.plusSeconds(300);

  private final MatchRepository matchRepository = mock(MatchRepository.class);
  private final MatchInvitationRepository invitationRepository =
      mock(MatchInvitationRepository.class);
  private final MatchStandingsQuery standingsQuery = mock(MatchStandingsQuery.class);
  private final MatchLifecycleService service =
      new MatchLifecycleService(
          matchRepository,
          invitationRepository,
          standingsQuery,
          new MatchProperties(
              Duration.ofMinutes(30),
              Duration.ofHours(24),
              Duration.ofMinutes(5),
              new MatchProperties.Scheduler(false, Duration.ofSeconds(5), 100)),
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID alice = UUID.randomUUID();
  private final UUID bob = UUID.randomUUID();
  private Match match;

  @BeforeEach
  void setUp() {
    match =
        Match.create(
            UUID.randomUUID(), MatchVisibility.PUBLIC, Match.DEFAULT_DURATION, alice, START);
    match.addPlayer(alice, PlayerSide.PLAYER_ONE, null, START);
    match.addPlayer(bob, PlayerSide.PLAYER_TWO, null, START);
    match.confirmReady(alice, START);
    match.confirmReady(bob, START);
    when(matchRepository.findByIdForUpdate(match.getId())).thenReturn(Optional.of(match));
    when(matchRepository.save(any(Match.class))).thenAnswer(call -> call.getArgument(0));
  }

  private void evaluated(UUID userId, String verdict, int testsPassed, boolean accepted) {
    service.onSubmissionEvaluated(
        match.getId(), userId, verdict, testsPassed, 10, SUBMITTED_AT, accepted);
  }

  private MatchPlayerResult resultOf(UUID userId) {
    return match.findPlayer(userId).map(MatchPlayer::getResult).orElseThrow();
  }

  @Test
  void acceptedSolutionShouldStopTheMatchAndWinOnceSettled() {
    evaluated(bob, "ACCEPTED", 10, true);
    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHING);

    when(standingsQuery.hasPendingSubmissions(match.getId())).thenReturn(false);
    when(standingsQuery.standings(eq(match.getId()), any()))
        .thenReturn(
            List.of(new PlayerStanding(bob, START.plusSeconds(300), 10, START.plusSeconds(300))));

    assertThat(service.finishIfSettled(match.getId())).isTrue();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHED);
    assertThat(match.getFinishedAt()).isEqualTo(NOW);
    assertThat(resultOf(bob)).isEqualTo(MatchPlayerResult.WIN);
    assertThat(resultOf(alice)).isEqualTo(MatchPlayerResult.LOSS);
    verify(standingsQuery).standings(match.getId(), START.plus(Match.DEFAULT_DURATION));
  }

  @Test
  void shouldWaitForPendingSubmissionsBeforeDecidingTheWinner() {
    evaluated(bob, "ACCEPTED", 10, true);
    when(standingsQuery.hasPendingSubmissions(match.getId())).thenReturn(true);

    assertThat(service.finishIfSettled(match.getId())).isFalse();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHING);
    verify(standingsQuery, never()).standings(any(), any());
  }

  @Test
  void evaluationShouldRecordProgressWithoutStoppingTheMatch() {
    match.pullPendingEvents();

    evaluated(alice, "WRONG_ANSWER", 7, false);

    assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    assertThat(match.pullPendingEvents())
        .singleElement()
        .satisfies(
            event ->
                assertThat(event.payload())
                    .isEqualTo(
                        new MatchEventPayload.SubmissionEvaluated(
                            alice, "WRONG_ANSWER", 7, 10, SUBMITTED_AT)));
  }

  @Test
  void evaluationAfterTheMatchStoppedShouldOnlyRecordProgress() {
    evaluated(bob, "ACCEPTED", 10, true);
    match.pullPendingEvents();

    evaluated(alice, "ACCEPTED", 10, true);

    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHING);
    assertThat(match.pullPendingEvents())
        .extracting(event -> event.payload().type())
        .containsExactly(MatchEventType.SUBMISSION_EVALUATED);
  }

  @Test
  void evaluationOfAFinishedMatchShouldChangeNothing() {
    match.beginFinishing();
    match.finishAsDraw(NOW);
    match.pullPendingEvents();

    evaluated(alice, "ACCEPTED", 10, true);

    assertThat(match.pullPendingEvents()).isEmpty();
    verify(matchRepository, never()).save(any());
  }

  @Test
  void timeoutShouldGiveTheWinToMostPassedTests() {
    match.beginFinishing();
    when(standingsQuery.standings(eq(match.getId()), any()))
        .thenReturn(
            List.of(
                new PlayerStanding(alice, null, 4, START.plusSeconds(60)),
                new PlayerStanding(bob, null, 2, START.plusSeconds(30))));

    service.finishIfSettled(match.getId());

    assertThat(resultOf(alice)).isEqualTo(MatchPlayerResult.WIN);
    assertThat(resultOf(bob)).isEqualTo(MatchPlayerResult.LOSS);
  }

  @Test
  void playersWithoutSubmissionsShouldDraw() {
    match.beginFinishing();
    when(standingsQuery.standings(eq(match.getId()), any())).thenReturn(List.of());

    service.finishIfSettled(match.getId());

    assertThat(match.getPlayers())
        .extracting(MatchPlayer::getResult)
        .containsOnly(MatchPlayerResult.DRAW);
  }

  @Test
  void reconciliationShouldStopActiveMatchWithAcceptedSubmission() {
    when(standingsQuery.hasAcceptedSubmission(match.getId())).thenReturn(false);
    assertThat(service.stopIfSolved(match.getId())).isFalse();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);

    when(standingsQuery.hasAcceptedSubmission(match.getId())).thenReturn(true);
    assertThat(service.stopIfSolved(match.getId())).isTrue();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.FINISHING);
    assertThat(service.stopIfSolved(match.getId())).isFalse();
  }

  @Test
  void activeMatchShouldNotBeFinishedDirectly() {
    assertThat(service.finishIfSettled(match.getId())).isFalse();
    assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    verify(matchRepository, never()).save(any(Match.class));
  }

  @Test
  void receivedSubmissionShouldBeRecordedWhileTheMatchIsActive() {
    match.pullPendingEvents();

    service.onSubmissionReceived(match.getId(), alice, SUBMITTED_AT);

    assertThat(match.pullPendingEvents())
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.payload())
                  .isEqualTo(new MatchEventPayload.SubmissionReceived(alice));
              assertThat(event.occurredAt()).isEqualTo(SUBMITTED_AT);
            });
    verify(matchRepository).save(match);
  }

  @Test
  void receivedSubmissionShouldChangeNothingOnceTheMatchStopped() {
    match.beginFinishing();
    match.pullPendingEvents();

    service.onSubmissionReceived(match.getId(), alice, SUBMITTED_AT);

    assertThat(match.pullPendingEvents()).isEmpty();
    verify(matchRepository, never()).save(any(Match.class));
  }
}
