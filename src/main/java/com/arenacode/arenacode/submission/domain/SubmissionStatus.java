package com.arenacode.arenacode.submission.domain;

/**
 * Estados de uma submissão (RF04). Na Fase 1 a submissão nasce {@code QUEUED} e a tabela de
 * submissões é a própria fila do worker (ADR 0006).
 *
 * <pre>
 * QUEUED -> RUNNING -> estado terminal (veredito, SYSTEM_ERROR)
 * RUNNING -> QUEUED (reivindicação expirada, nova tentativa)
 * QUEUED | RUNNING -> CANCELLED
 * </pre>
 *
 * <p>Estado terminal é imutável.
 */
public enum SubmissionStatus {
  QUEUED,
  RUNNING,
  ACCEPTED,
  WRONG_ANSWER,
  COMPILATION_ERROR,
  RUNTIME_ERROR,
  TIME_LIMIT_EXCEEDED,
  MEMORY_LIMIT_EXCEEDED,
  OUTPUT_LIMIT_EXCEEDED,
  SYSTEM_ERROR,
  CANCELLED;

  public boolean isTerminal() {
    return this != QUEUED && this != RUNNING;
  }

  /** Estado terminal que corresponde a um veredito do sandbox. */
  public static SubmissionStatus of(Verdict verdict) {
    return SubmissionStatus.valueOf(verdict.name());
  }
}
