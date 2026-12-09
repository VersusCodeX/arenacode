package com.arenacode.arenacode.submission.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Desempenho de um jogador nas submissões de uma partida, já com {@code SYSTEM_ERROR} contando como
 * zero testes aprovados.
 *
 * @param firstAcceptedAt menor {@code submitted_at} entre as submissões {@code ACCEPTED}
 * @param bestPassedTests maior número de testes aprovados numa submissão
 * @param bestPassedAt menor {@code submitted_at} que atingiu {@code bestPassedTests}; nulo quando
 *     ele é zero
 */
public record SubmissionStanding(
    UUID userId, Instant firstAcceptedAt, int bestPassedTests, Instant bestPassedAt) {}
