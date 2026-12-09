package com.arenacode.arenacode.submission.adapter.out.persistence;

import com.arenacode.arenacode.submission.application.SubmissionRepository;
import com.arenacode.arenacode.submission.application.SubmissionStanding;
import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.Submission;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Implementa {@link SubmissionRepository} com Spring Data JPA e, no placar, SQL direto. */
@Repository
class SubmissionPersistenceAdapter implements SubmissionRepository {

  /**
   * Desempenho por jogador (requirements.md, RF03). {@code SYSTEM_ERROR} e submissões ainda sem
   * resultado contam como zero testes aprovados.
   */
  private static final String STANDINGS_SQL =
      """
      WITH scored AS (
          SELECT s.user_id, s.status, s.submitted_at,
                 CASE WHEN s.status = 'SYSTEM_ERROR' THEN 0
                      ELSE COALESCE(r.tests_passed, 0) END AS passed
          FROM submissions s
          LEFT JOIN execution_results r ON r.submission_id = s.id
          WHERE s.match_id = :matchId AND s.submitted_at < :cutoff
      ), best AS (
          SELECT user_id, max(passed) AS best_passed FROM scored GROUP BY user_id
      )
      SELECT b.user_id,
             b.best_passed,
             (SELECT min(sc.submitted_at) FROM scored sc
               WHERE sc.user_id = b.user_id AND sc.status = 'ACCEPTED') AS first_accepted_at,
             (SELECT min(sc.submitted_at) FROM scored sc
               WHERE sc.user_id = b.user_id AND b.best_passed > 0
                 AND sc.passed = b.best_passed) AS best_passed_at
      FROM best b
      """;

  private final SubmissionJpaRepository jpaRepository;
  private final NamedParameterJdbcTemplate jdbcTemplate;

  SubmissionPersistenceAdapter(
      SubmissionJpaRepository jpaRepository, NamedParameterJdbcTemplate jdbcTemplate) {
    this.jpaRepository = jpaRepository;
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  @Transactional
  public Submission save(Submission submission) {
    SubmissionJpaEntity entity =
        jpaRepository.findById(submission.getId()).orElseGet(() -> newEntity(submission));
    entity.applyState(
        submission.getStatus(),
        submission.getClaimedAt(),
        submission.getExecutionAttempts(),
        submission.getEvaluatedAt(),
        resultEntity(entity, submission));
    // saveAndFlush: violações de constraint (como a chave de idempotência repetida) aparecem aqui.
    return toDomain(jpaRepository.saveAndFlush(entity));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Submission> findById(UUID id) {
    return jpaRepository.findWithResultById(id).map(SubmissionPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Submission> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey) {
    return jpaRepository
        .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
        .map(SubmissionPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Instant> findLastSubmittedAt(UUID matchId, UUID userId) {
    return jpaRepository.findLastSubmittedAt(matchId, userId);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasPending(UUID matchId) {
    return jpaRepository.existsPendingByMatchId(matchId);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasAccepted(UUID matchId) {
    return jpaRepository.existsAcceptedByMatchId(matchId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<SubmissionStanding> standings(UUID matchId, Instant cutoff) {
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("matchId", matchId)
            .addValue("cutoff", Timestamp.from(cutoff));
    return jdbcTemplate.query(STANDINGS_SQL, params, (rs, row) -> toStanding(rs));
  }

  private static SubmissionStanding toStanding(ResultSet rs) throws SQLException {
    return new SubmissionStanding(
        rs.getObject("user_id", UUID.class),
        instant(rs, "first_accepted_at"),
        rs.getInt("best_passed"),
        instant(rs, "best_passed_at"));
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    Timestamp timestamp = rs.getTimestamp(column);
    return timestamp == null ? null : timestamp.toInstant();
  }

  private static SubmissionJpaEntity newEntity(Submission submission) {
    return new SubmissionJpaEntity(
        submission.getId(),
        submission.getMatchId(),
        submission.getUserId(),
        submission.getProblemId(),
        submission.getLanguage(),
        submission.getSourceCode(),
        submission.getIdempotencyKey(),
        submission.getStatus(),
        submission.getSubmittedAt(),
        submission.getClaimedAt(),
        submission.getExecutionAttempts(),
        submission.getEvaluatedAt());
  }

  private static ExecutionResultJpaEntity resultEntity(
      SubmissionJpaEntity entity, Submission submission) {
    ExecutionResult result = submission.getResult();
    if (result == null) {
      return null;
    }
    return new ExecutionResultJpaEntity(
        UUID.randomUUID(),
        entity,
        result.verdict(),
        result.testsTotal(),
        result.testsPassed(),
        result.executionMs(),
        result.memoryKb(),
        submission.getEvaluatedAt());
  }

  static Submission toDomain(SubmissionJpaEntity entity) {
    ExecutionResultJpaEntity result = entity.getResult();
    return Submission.restore(
        entity.getId(),
        entity.getMatchId(),
        entity.getUserId(),
        entity.getProblemId(),
        entity.getLanguage(),
        entity.getSourceCode(),
        entity.getIdempotencyKey(),
        entity.getStatus(),
        entity.getSubmittedAt(),
        entity.getClaimedAt(),
        entity.getExecutionAttempts(),
        entity.getEvaluatedAt(),
        result == null
            ? null
            : new ExecutionResult(
                result.getVerdict(),
                result.getTestsTotal(),
                result.getTestsPassed(),
                result.getExecutionMs(),
                result.getMemoryKb()));
  }
}
