package com.arenacode.arenacode.submission.adapter.out.persistence;

import com.arenacode.arenacode.submission.application.ClaimedSubmission;
import com.arenacode.arenacode.submission.application.Judgement;
import com.arenacode.arenacode.submission.application.SubmissionQueue;
import com.arenacode.arenacode.submission.application.SubmissionRepository;
import com.arenacode.arenacode.submission.application.SubmissionStanding;
import com.arenacode.arenacode.submission.application.SubmissionSummary;
import com.arenacode.arenacode.submission.domain.ExecutionResult;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.Submission;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementa {@link SubmissionRepository} e {@link SubmissionQueue} com Spring Data JPA e, no
 * placar e na reivindicação da fila, SQL direto.
 */
@Repository
class SubmissionPersistenceAdapter implements SubmissionRepository, SubmissionQueue {

  /** Reivindicação da fila (ADR 0006): uma submissão por vez, sem disputar travas. */
  private static final String CLAIM_SQL =
      """
      UPDATE submissions
         SET status = 'RUNNING', claimed_at = :now, execution_attempts = execution_attempts + 1
       WHERE id = (SELECT id FROM submissions
                    WHERE status = 'QUEUED'
                    ORDER BY submitted_at
                    LIMIT 1
                    FOR UPDATE SKIP LOCKED)
      RETURNING id, match_id, user_id, problem_id, language, source_code, execution_attempts
      """;

  /** Limite da coluna {@code execution_results.compiler_output} (V12), em bytes. */
  private static final int MAX_COMPILER_OUTPUT_BYTES = 65_536;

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

  /**
   * Submissões da partida para o placar e o resultado (issue #41). {@code SYSTEM_ERROR} fica sem
   * contagem de testes, como as submissões ainda sem resultado.
   */
  private static final String SUMMARIES_SQL =
      """
      SELECT s.user_id, s.status, s.submitted_at,
             CASE WHEN s.status = 'SYSTEM_ERROR' THEN NULL ELSE r.tests_passed END AS tests_passed,
             CASE WHEN s.status = 'SYSTEM_ERROR' THEN NULL ELSE r.tests_total END AS tests_total
      FROM submissions s
      LEFT JOIN execution_results r ON r.submission_id = s.id
      WHERE s.match_id = :matchId
      ORDER BY s.submitted_at, s.id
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

  @Override
  @Transactional(readOnly = true)
  public List<SubmissionSummary> summaries(UUID matchId) {
    return jdbcTemplate.query(
        SUMMARIES_SQL,
        new MapSqlParameterSource("matchId", matchId),
        (rs, row) ->
            new SubmissionSummary(
                rs.getObject("user_id", UUID.class),
                SubmissionStatus.valueOf(rs.getString("status")),
                rs.getObject("tests_passed", Integer.class),
                rs.getObject("tests_total", Integer.class),
                instant(rs, "submitted_at")));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> findCompilerOutput(UUID submissionId) {
    return jpaRepository.findCompilerOutput(submissionId);
  }

  @Override
  @Transactional
  public Optional<ClaimedSubmission> claimNext(Instant now) {
    List<ClaimedSubmission> claimed =
        jdbcTemplate.query(
            CLAIM_SQL,
            new MapSqlParameterSource("now", Timestamp.from(now)),
            (rs, row) ->
                new ClaimedSubmission(
                    rs.getObject("id", UUID.class),
                    rs.getObject("match_id", UUID.class),
                    rs.getObject("user_id", UUID.class),
                    rs.getObject("problem_id", UUID.class),
                    ProgrammingLanguage.valueOf(rs.getString("language")),
                    rs.getString("source_code"),
                    rs.getInt("execution_attempts")));
    return claimed.stream().findFirst();
  }

  @Override
  @Transactional
  public Optional<Submission> complete(ClaimedSubmission claim, Judgement judgement, Instant now) {
    return updateClaimed(
        claim.submissionId(),
        submission -> holds(submission, claim),
        (entity, submission) -> {
          submission.complete(judgement.result(), now);
          ExecutionResultJpaEntity result = resultEntity(entity, submission);
          result.attachDetails(
              compilerOutput(judgement.compilerOutput()),
              judgement.testCases().stream()
                  .map(
                      outcome ->
                          new TestCaseResultJpaEntity(
                              result,
                              outcome.testCaseId(),
                              outcome.ordinal(),
                              outcome.verdict(),
                              outcome.executionMs(),
                              outcome.memoryKb()))
                  .toList());
          return result;
        });
  }

  @Override
  @Transactional
  public Optional<Submission> release(ClaimedSubmission claim, int maxAttempts, Instant now) {
    return updateClaimed(
        claim.submissionId(),
        submission -> holds(submission, claim),
        (entity, submission) -> {
          submission.releaseClaim(maxAttempts, now);
          return null;
        });
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findExpiredClaims(Instant claimedBefore, int limit) {
    return jpaRepository.findExpiredClaimIds(claimedBefore, limit);
  }

  @Override
  @Transactional
  public Optional<Submission> recoverExpiredClaim(
      UUID submissionId, Instant claimedBefore, int maxAttempts, Instant now) {
    return updateClaimed(
        submissionId,
        submission ->
            submission.getStatus() == SubmissionStatus.RUNNING
                && submission.getClaimedAt() != null
                && submission.getClaimedAt().isBefore(claimedBefore),
        (entity, submission) -> {
          submission.releaseClaim(maxAttempts, now);
          return null;
        });
  }

  /**
   * Trava a submissão, confere a condição e aplica a mudança do domínio. {@code change} devolve o
   * resultado a gravar, ou {@code null} quando não há resultado novo.
   */
  private Optional<Submission> updateClaimed(
      UUID submissionId,
      Predicate<Submission> condition,
      BiFunction<SubmissionJpaEntity, Submission, ExecutionResultJpaEntity> change) {
    Optional<SubmissionJpaEntity> locked = jpaRepository.findByIdForUpdate(submissionId);
    if (locked.isEmpty()) {
      return Optional.empty();
    }
    SubmissionJpaEntity entity = locked.get();
    Submission submission = toDomain(entity);
    if (!condition.test(submission)) {
      return Optional.empty();
    }
    ExecutionResultJpaEntity result = change.apply(entity, submission);
    entity.applyState(
        submission.getStatus(),
        submission.getClaimedAt(),
        submission.getExecutionAttempts(),
        submission.getEvaluatedAt(),
        result);
    // A entidade está gerenciada (travada acima): o flush grava a mudança e persiste o resultado
    // novo em cascata. saveAndFlush faria merge, que não desce aos resultados por caso.
    jpaRepository.flush();
    return Optional.of(toDomain(entity));
  }

  private static boolean holds(Submission submission, ClaimedSubmission claim) {
    return submission.getStatus() == SubmissionStatus.RUNNING
        && submission.getExecutionAttempts() == claim.attempt();
  }

  /** Saída do compilador cabendo na coluna; o PostgreSQL não aceita o caractere NUL em texto. */
  static String compilerOutput(String output) {
    if (output == null || output.isBlank()) {
      return null;
    }
    String text = output.replace("\u0000", "");
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    if (bytes.length <= MAX_COMPILER_OUTPUT_BYTES) {
      return text;
    }
    CharsetDecoder decoder =
        StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.IGNORE);
    try {
      return decoder.decode(ByteBuffer.wrap(bytes, 0, MAX_COMPILER_OUTPUT_BYTES)).toString();
    } catch (CharacterCodingException e) {
      return text.substring(0, MAX_COMPILER_OUTPUT_BYTES / 4);
    }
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
