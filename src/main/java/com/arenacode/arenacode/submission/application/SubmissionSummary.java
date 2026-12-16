package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.SubmissionStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * Uma submissão da partida no placar e no resultado (issue #41), sem código-fonte nem dados de
 * casos de teste.
 *
 * @param testsPassed nulo sem resultado: na fila, em execução, {@code SYSTEM_ERROR} ou {@code
 *     CANCELLED}
 * @param testsTotal nulo nos mesmos casos de {@code testsPassed}
 */
public record SubmissionSummary(
    UUID userId,
    SubmissionStatus status,
    Integer testsPassed,
    Integer testsTotal,
    Instant submittedAt) {}
