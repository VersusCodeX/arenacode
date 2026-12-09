package com.arenacode.arenacode.submission.adapter.out.persistence;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Mapeamento JPA de {@code submissions}. O domínio fica em {@code submission.domain}. */
@Entity
@Table(name = "submissions")
class SubmissionJpaEntity {

  @Id private UUID id;

  @Column(name = "match_id", nullable = false, updatable = false)
  private UUID matchId;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "problem_id", nullable = false, updatable = false)
  private UUID problemId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30, updatable = false)
  private ProgrammingLanguage language;

  @Column(name = "source_code", nullable = false, updatable = false, columnDefinition = "TEXT")
  private String sourceCode;

  @Column(name = "idempotency_key", length = 100, updatable = false)
  private String idempotencyKey;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private SubmissionStatus status;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @Column(name = "claimed_at")
  private Instant claimedAt;

  @Column(name = "execution_attempts", nullable = false)
  private int executionAttempts;

  @Column(name = "evaluated_at")
  private Instant evaluatedAt;

  @OneToOne(
      mappedBy = "submission",
      cascade = {CascadeType.PERSIST, CascadeType.MERGE})
  private ExecutionResultJpaEntity result;

  protected SubmissionJpaEntity() {}

  SubmissionJpaEntity(
      UUID id,
      UUID matchId,
      UUID userId,
      UUID problemId,
      ProgrammingLanguage language,
      String sourceCode,
      String idempotencyKey,
      SubmissionStatus status,
      Instant submittedAt,
      Instant claimedAt,
      int executionAttempts,
      Instant evaluatedAt) {
    this.id = id;
    this.matchId = matchId;
    this.userId = userId;
    this.problemId = problemId;
    this.language = language;
    this.sourceCode = sourceCode;
    this.idempotencyKey = idempotencyKey;
    this.status = status;
    this.submittedAt = submittedAt;
    this.claimedAt = claimedAt;
    this.executionAttempts = executionAttempts;
    this.evaluatedAt = evaluatedAt;
  }

  /** Atualiza o estado mutável; o resultado, uma vez gravado, não muda. */
  void applyState(
      SubmissionStatus status,
      Instant claimedAt,
      int executionAttempts,
      Instant evaluatedAt,
      ExecutionResultJpaEntity result) {
    this.status = status;
    this.claimedAt = claimedAt;
    this.executionAttempts = executionAttempts;
    this.evaluatedAt = evaluatedAt;
    if (this.result == null) {
      this.result = result;
    }
  }

  UUID getId() {
    return id;
  }

  UUID getMatchId() {
    return matchId;
  }

  UUID getUserId() {
    return userId;
  }

  UUID getProblemId() {
    return problemId;
  }

  ProgrammingLanguage getLanguage() {
    return language;
  }

  String getSourceCode() {
    return sourceCode;
  }

  String getIdempotencyKey() {
    return idempotencyKey;
  }

  SubmissionStatus getStatus() {
    return status;
  }

  Instant getSubmittedAt() {
    return submittedAt;
  }

  Instant getClaimedAt() {
    return claimedAt;
  }

  int getExecutionAttempts() {
    return executionAttempts;
  }

  Instant getEvaluatedAt() {
    return evaluatedAt;
  }

  ExecutionResultJpaEntity getResult() {
    return result;
  }
}
