package com.arenacode.arenacode.submission.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SubmissionJpaRepository extends JpaRepository<SubmissionJpaEntity, UUID> {

  @EntityGraph(attributePaths = "result")
  Optional<SubmissionJpaEntity> findWithResultById(UUID id);

  @EntityGraph(attributePaths = "result")
  Optional<SubmissionJpaEntity> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

  @Query(
      "SELECT max(s.submittedAt) FROM SubmissionJpaEntity s"
          + " WHERE s.matchId = :matchId AND s.userId = :userId")
  Optional<Instant> findLastSubmittedAt(
      @Param("matchId") UUID matchId, @Param("userId") UUID userId);

  @Query(
      value =
          "SELECT EXISTS (SELECT 1 FROM submissions WHERE match_id = :matchId"
              + " AND status IN ('QUEUED', 'RUNNING'))",
      nativeQuery = true)
  boolean existsPendingByMatchId(@Param("matchId") UUID matchId);

  @Query(
      value =
          "SELECT EXISTS (SELECT 1 FROM submissions WHERE match_id = :matchId"
              + " AND status = 'ACCEPTED')",
      nativeQuery = true)
  boolean existsAcceptedByMatchId(@Param("matchId") UUID matchId);
}
