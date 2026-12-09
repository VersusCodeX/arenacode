package com.arenacode.arenacode.match.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.platform.exception.BusinessRuleViolationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchRoomServiceTest {

  private final MatchRepository matchRepository = mock(MatchRepository.class);
  private final MatchInvitationRepository invitationRepository =
      mock(MatchInvitationRepository.class);
  private final ProblemSelector problemSelector = mock(ProblemSelector.class);
  private final MatchRoomService service =
      new MatchRoomService(
          matchRepository,
          invitationRepository,
          problemSelector,
          new MatchProperties(
              Duration.ofMinutes(30),
              Duration.ofHours(24),
              Duration.ofMinutes(5),
              new MatchProperties.Scheduler(false, Duration.ofSeconds(5), 100)),
          Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC));

  @Test
  void shouldRefuseRoomWhenNoProblemIsPlayable() {
    when(problemSelector.pickPlayableProblem()).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.createRoom(UUID.randomUUID(), MatchVisibility.PUBLIC))
        .isInstanceOf(BusinessRuleViolationException.class)
        .hasMessageContaining("No published problem");
    verify(matchRepository, never()).save(any(Match.class));
  }
}
