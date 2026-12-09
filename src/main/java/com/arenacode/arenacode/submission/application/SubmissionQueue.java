package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.Submission;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Fila de submissões da Fase 1: a própria tabela {@code submissions} (ADR 0006). Cada operação roda
 * numa transação curta; a execução no sandbox acontece fora delas.
 */
public interface SubmissionQueue {

  /**
   * Reivindica a submissão {@code QUEUED} mais antiga ({@code FOR UPDATE SKIP LOCKED}): passa a
   * {@code RUNNING}, com {@code claimed_at} e mais uma tentativa. Vários workers podem chamar ao
   * mesmo tempo sem pegar a mesma submissão.
   */
  Optional<ClaimedSubmission> claimNext(Instant now);

  /**
   * Grava a avaliação (status terminal, resultado, resultado por caso e saída do compilador) numa
   * transação. Vazio, sem gravar nada, se a reivindicação não vale mais.
   */
  Optional<Submission> complete(ClaimedSubmission claim, Judgement judgement, Instant now);

  /**
   * Falha de infraestrutura: devolve a submissão à fila ou, na última tentativa, a encerra em
   * {@code SYSTEM_ERROR}. Vazio se a reivindicação não vale mais.
   */
  Optional<Submission> release(ClaimedSubmission claim, int maxAttempts, Instant now);

  /** Submissões {@code RUNNING} reivindicadas antes de {@code claimedBefore}. */
  List<UUID> findExpiredClaims(Instant claimedBefore, int limit);

  /**
   * Recupera uma reivindicação expirada, como {@link #release}. Vazio se a submissão não está mais
   * {@code RUNNING} ou foi reivindicada depois de {@code claimedBefore}.
   */
  Optional<Submission> recoverExpiredClaim(
      UUID submissionId, Instant claimedBefore, int maxAttempts, Instant now);
}
