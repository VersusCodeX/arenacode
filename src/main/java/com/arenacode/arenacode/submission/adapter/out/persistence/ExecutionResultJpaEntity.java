package com.arenacode.arenacode.submission.adapter.out.persistence;

import com.arenacode.arenacode.submission.domain.Verdict;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Mapeamento JPA de {@code execution_results}: no máximo um por submissão. */
@Entity
@Table(name = "execution_results")
class ExecutionResultJpaEntity {

  @Id private UUID id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "submission_id", nullable = false, updatable = false)
  private SubmissionJpaEntity submission;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private Verdict verdict;

  @Column(name = "tests_total", nullable = false)
  private int testsTotal;

  @Column(name = "tests_passed", nullable = false)
  private int testsPassed;

  @Column(name = "execution_ms")
  private Integer executionMs;

  @Column(name = "memory_kb")
  private Integer memoryKb;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "compiler_output", updatable = false, columnDefinition = "TEXT")
  private String compilerOutput;

  @OneToMany(mappedBy = "executionResult", cascade = CascadeType.PERSIST)
  @OrderBy("ordinal ASC")
  private List<TestCaseResultJpaEntity> testCaseResults = new ArrayList<>();

  protected ExecutionResultJpaEntity() {}

  ExecutionResultJpaEntity(
      UUID id,
      SubmissionJpaEntity submission,
      Verdict verdict,
      int testsTotal,
      int testsPassed,
      Integer executionMs,
      Integer memoryKb,
      Instant createdAt) {
    this.id = id;
    this.submission = submission;
    this.verdict = verdict;
    this.testsTotal = testsTotal;
    this.testsPassed = testsPassed;
    this.executionMs = executionMs;
    this.memoryKb = memoryKb;
    this.createdAt = createdAt;
  }

  UUID getId() {
    return id;
  }

  Verdict getVerdict() {
    return verdict;
  }

  int getTestsTotal() {
    return testsTotal;
  }

  int getTestsPassed() {
    return testsPassed;
  }

  Integer getExecutionMs() {
    return executionMs;
  }

  Integer getMemoryKb() {
    return memoryKb;
  }

  Instant getCreatedAt() {
    return createdAt;
  }

  String getCompilerOutput() {
    return compilerOutput;
  }

  /** Detalhes gravados pelo worker junto com o resultado. */
  void attachDetails(String compilerOutput, List<TestCaseResultJpaEntity> testCaseResults) {
    this.compilerOutput = compilerOutput;
    this.testCaseResults.addAll(testCaseResults);
  }
}
