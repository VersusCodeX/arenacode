package com.arenacode.arenacode.submission.adapter.out.persistence;

import com.arenacode.arenacode.submission.domain.Verdict;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** Mapeamento JPA de {@code test_case_results} (V12): veredito e métricas de cada caso. */
@Entity
@Table(name = "test_case_results")
class TestCaseResultJpaEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "execution_result_id", nullable = false, updatable = false)
  private ExecutionResultJpaEntity executionResult;

  @Column(name = "test_case_id", updatable = false)
  private UUID testCaseId;

  @Column(nullable = false, updatable = false)
  private int ordinal;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 30)
  private Verdict verdict;

  @Column(name = "execution_ms", updatable = false)
  private Integer executionMs;

  @Column(name = "memory_kb", updatable = false)
  private Integer memoryKb;

  protected TestCaseResultJpaEntity() {}

  TestCaseResultJpaEntity(
      ExecutionResultJpaEntity executionResult,
      UUID testCaseId,
      int ordinal,
      Verdict verdict,
      Integer executionMs,
      Integer memoryKb) {
    this.id = UUID.randomUUID();
    this.executionResult = executionResult;
    this.testCaseId = testCaseId;
    this.ordinal = ordinal;
    this.verdict = verdict;
    this.executionMs = executionMs;
    this.memoryKb = memoryKb;
  }
}
