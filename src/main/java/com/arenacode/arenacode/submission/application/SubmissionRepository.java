package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.Submission;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de saída para persistência e consultas de submissões. */
public interface SubmissionRepository {

  /**
   * Persiste a submissão e o resultado, se houver. Falha com {@code
   * DataIntegrityViolationException} quando o usuário já usou a mesma chave de idempotência.
   */
  Submission save(Submission submission);

  Optional<Submission> findById(UUID id);

  Optional<Submission> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

  /** Horário da última submissão do jogador na partida. */
  Optional<Instant> findLastSubmittedAt(UUID matchId, UUID userId);

  /** Indica se a partida tem submissão na fila ou em execução. */
  boolean hasPending(UUID matchId);

  /** Indica se a partida tem submissão {@code ACCEPTED}. */
  boolean hasAccepted(UUID matchId);

  /** Saída do compilador gravada com o resultado; vazia quando não houve saída. */
  Optional<String> findCompilerOutput(UUID submissionId);

  /** Desempenho por jogador, só com submissões recebidas antes de {@code cutoff}. */
  List<SubmissionStanding> standings(UUID matchId, Instant cutoff);

  /** Todas as submissões da partida, em ordem de envio. */
  List<SubmissionSummary> summaries(UUID matchId);
}
