package com.arenacode.arenacode.submission.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Código enviado por um jogador durante uma partida (RF04). Nasce na fila ({@code QUEUED}); o
 * worker a reivindica ({@code RUNNING}) e grava o resultado, que leva a um estado terminal
 * imutável.
 */
public final class Submission {

  public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

  private final UUID id;
  private final UUID matchId;
  private final UUID userId;
  private final UUID problemId;
  private final ProgrammingLanguage language;
  private final String sourceCode;
  private final String idempotencyKey;
  private final Instant submittedAt;
  private SubmissionStatus status;
  private Instant claimedAt;
  private int executionAttempts;
  private Instant evaluatedAt;
  private ExecutionResult result;

  private Submission(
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
      Instant evaluatedAt,
      ExecutionResult result) {
    this.id = Objects.requireNonNull(id, "id must not be null");
    this.matchId = Objects.requireNonNull(matchId, "matchId must not be null");
    this.userId = Objects.requireNonNull(userId, "userId must not be null");
    this.problemId = Objects.requireNonNull(problemId, "problemId must not be null");
    this.language = Objects.requireNonNull(language, "language must not be null");
    this.sourceCode = requireSource(sourceCode);
    this.idempotencyKey = validateIdempotencyKey(idempotencyKey);
    this.status = Objects.requireNonNull(status, "status must not be null");
    this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt must not be null");
    this.claimedAt = claimedAt;
    if (executionAttempts < 0) {
      throw new IllegalArgumentException("executionAttempts must not be negative");
    }
    this.executionAttempts = executionAttempts;
    this.evaluatedAt = evaluatedAt;
    this.result = result;
  }

  /** Recebe uma submissão e a coloca na fila. A linguagem precisa estar habilitada. */
  public static Submission submit(
      UUID matchId,
      UUID userId,
      UUID problemId,
      ProgrammingLanguage language,
      String sourceCode,
      String idempotencyKey,
      Instant now) {
    Objects.requireNonNull(language, "language must not be null");
    if (!language.isSupported()) {
      throw new IllegalArgumentException("Language " + language + " is not supported");
    }
    return new Submission(
        UUID.randomUUID(),
        matchId,
        userId,
        problemId,
        language,
        sourceCode,
        idempotencyKey,
        SubmissionStatus.QUEUED,
        now,
        null,
        0,
        null,
        null);
  }

  /** Reconstitui uma submissão já persistida. Uso restrito a adapters de persistência. */
  public static Submission restore(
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
      Instant evaluatedAt,
      ExecutionResult result) {
    return new Submission(
        id,
        matchId,
        userId,
        problemId,
        language,
        sourceCode,
        idempotencyKey,
        status,
        submittedAt,
        claimedAt,
        executionAttempts,
        evaluatedAt,
        result);
  }

  /** O worker reivindica a submissão para executá-la: {@code QUEUED} → {@code RUNNING}. */
  public void claim(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    if (status != SubmissionStatus.QUEUED) {
      throw new InvalidSubmissionStateException(status, "claim");
    }
    status = SubmissionStatus.RUNNING;
    claimedAt = now;
    executionAttempts++;
  }

  /** Grava o resultado da execução: {@code RUNNING} → estado do veredito. */
  public void complete(ExecutionResult executionResult, Instant now) {
    Objects.requireNonNull(executionResult, "executionResult must not be null");
    Objects.requireNonNull(now, "now must not be null");
    if (status != SubmissionStatus.RUNNING) {
      throw new InvalidSubmissionStateException(status, "complete");
    }
    status = SubmissionStatus.of(executionResult.verdict());
    result = executionResult;
    evaluatedAt = now;
  }

  /**
   * Devolve à fila a submissão cuja execução falhou por infraestrutura ou cuja reivindicação
   * expirou ({@code RUNNING} → {@code QUEUED}). Na última tentativa permitida, ela termina em
   * {@code SYSTEM_ERROR}, para que toda submissão chegue a um estado terminal (ADR 0006).
   */
  public void releaseClaim(int maxAttempts, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("maxAttempts must be positive");
    }
    if (status != SubmissionStatus.RUNNING) {
      throw new InvalidSubmissionStateException(status, "release");
    }
    if (executionAttempts >= maxAttempts) {
      failWithSystemError(now);
      return;
    }
    status = SubmissionStatus.QUEUED;
    claimedAt = null;
  }

  /** Encerra sem resultado de execução, por falha de infraestrutura: → {@code SYSTEM_ERROR}. */
  public void failWithSystemError(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    if (status.isTerminal()) {
      throw new InvalidSubmissionStateException(status, "fail");
    }
    status = SubmissionStatus.SYSTEM_ERROR;
    evaluatedAt = now;
  }

  public boolean isTerminal() {
    return status.isTerminal();
  }

  public boolean isOwnedBy(UUID candidateUserId) {
    return userId.equals(candidateUserId);
  }

  private static String requireSource(String sourceCode) {
    Objects.requireNonNull(sourceCode, "sourceCode must not be null");
    if (sourceCode.isBlank()) {
      throw new IllegalArgumentException("sourceCode must not be blank");
    }
    return sourceCode;
  }

  /** Chave de idempotência opcional: 1 a 100 caracteres ASCII visíveis. */
  public static boolean isValidIdempotencyKey(String key) {
    return key == null
        || !key.isEmpty()
            && key.length() <= MAX_IDEMPOTENCY_KEY_LENGTH
            && key.chars().allMatch(c -> c >= 0x21 && c <= 0x7e);
  }

  private static String validateIdempotencyKey(String key) {
    if (!isValidIdempotencyKey(key)) {
      throw new IllegalArgumentException("Invalid idempotency key");
    }
    return key;
  }

  public UUID getId() {
    return id;
  }

  public UUID getMatchId() {
    return matchId;
  }

  public UUID getUserId() {
    return userId;
  }

  public UUID getProblemId() {
    return problemId;
  }

  public ProgrammingLanguage getLanguage() {
    return language;
  }

  public String getSourceCode() {
    return sourceCode;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public SubmissionStatus getStatus() {
    return status;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getClaimedAt() {
    return claimedAt;
  }

  public int getExecutionAttempts() {
    return executionAttempts;
  }

  public Instant getEvaluatedAt() {
    return evaluatedAt;
  }

  /** Resultado da execução; {@code null} enquanto não avaliada ou em {@code SYSTEM_ERROR}. */
  public ExecutionResult getResult() {
    return result;
  }
}
