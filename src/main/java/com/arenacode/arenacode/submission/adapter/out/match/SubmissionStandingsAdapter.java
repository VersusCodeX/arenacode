package com.arenacode.arenacode.submission.adapter.out.match;

import com.arenacode.arenacode.match.application.MatchStandingsQuery;
import com.arenacode.arenacode.match.application.MatchStandingsQuery.SubmissionSummary;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import com.arenacode.arenacode.submission.application.SubmissionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Implementa o port {@link MatchStandingsQuery} do módulo de partidas sobre as submissões. Fica
 * deste lado para que a dependência entre os módulos vá só de submissões para partidas.
 */
@Component
class SubmissionStandingsAdapter implements MatchStandingsQuery {

  private final SubmissionRepository submissionRepository;

  SubmissionStandingsAdapter(SubmissionRepository submissionRepository) {
    this.submissionRepository = submissionRepository;
  }

  @Override
  public boolean hasPendingSubmissions(UUID matchId) {
    return submissionRepository.hasPending(matchId);
  }

  @Override
  public boolean hasAcceptedSubmission(UUID matchId) {
    return submissionRepository.hasAccepted(matchId);
  }

  @Override
  public List<PlayerStanding> standings(UUID matchId, Instant cutoff) {
    return submissionRepository.standings(matchId, cutoff).stream()
        .map(
            standing ->
                new PlayerStanding(
                    standing.userId(),
                    standing.firstAcceptedAt(),
                    standing.bestPassedTests(),
                    standing.bestPassedAt()))
        .toList();
  }

  @Override
  public List<SubmissionSummary> submissions(UUID matchId) {
    return submissionRepository.summaries(matchId).stream()
        .map(
            summary ->
                new SubmissionSummary(
                    summary.userId(),
                    summary.status().name(),
                    !summary.status().isTerminal(),
                    summary.testsPassed(),
                    summary.testsTotal(),
                    summary.submittedAt()))
        .toList();
  }
}
