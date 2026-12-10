package com.arenacode.arenacode.submission.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SubmissionJpaRepository extends JpaRepository<SubmissionJpaEntity, UUID> {

  @EntityGraph(attributePaths = "result")
  Optional<SubmissionJpaEntity> findWithResultById(UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM SubmissionJpaEntity s WHERE s.id = :id")
  Optional<SubmissionJpaEntity> findByIdForUpdate(@Param("id") UUID id);

  @Query(
      value =
          "SELECT id FROM submissions WHERE status = 'RUNNING' AND claimed_at < :claimedBefore"
              + " ORDER BY claimed_at LIMIT :limit",
      nativeQuery = true)
  List<UUID> findExpiredClaimIds(
      @Param("claimedBefore") Instant claimedBefore, @Param("limit") int limit);

  @Query(
      "SELECT r.compilerOutput FROM ExecutionResultJpaEntity r"
          + " WHERE r.submission.id = :submissionId")
  Optional<String> findCompilerOutput(@Param("submissionId") UUID submissionId);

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
