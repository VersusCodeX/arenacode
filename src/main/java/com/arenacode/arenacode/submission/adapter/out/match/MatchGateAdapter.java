package com.arenacode.arenacode.submission.adapter.out.match;

import com.arenacode.arenacode.match.application.MatchLifecycleService;
import com.arenacode.arenacode.match.application.MatchParticipationQuery;
import com.arenacode.arenacode.submission.application.MatchGate;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa {@link MatchGate} com a consulta pública do módulo de partidas. */
@Component
class MatchGateAdapter implements MatchGate {

  private final MatchParticipationQuery participationQuery;
  private final MatchLifecycleService lifecycleService;

  MatchGateAdapter(
      MatchParticipationQuery participationQuery, MatchLifecycleService lifecycleService) {
    this.participationQuery = participationQuery;
    this.lifecycleService = lifecycleService;
  }

  @Override
  public Optional<MatchAccess> lockForSubmission(UUID matchId, UUID userId, Instant now) {
    return participationQuery
        .lockForSubmission(matchId, userId, now)
        .map(
            participation ->
                new MatchAccess(
                    participation.problemId(),
                    participation.privateMatch(),
                    participation.player(),
                    participation.acceptingSubmissions()));
  }

  @Override
  public void recordSubmissionReceived(UUID matchId, UUID userId, Instant submittedAt) {
    lifecycleService.onSubmissionReceived(matchId, userId, submittedAt);
  }
}
