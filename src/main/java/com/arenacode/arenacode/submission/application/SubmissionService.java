package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.platform.exception.BusinessRuleViolationException;
import com.arenacode.arenacode.platform.exception.ConflictException;
import com.arenacode.arenacode.platform.exception.ResourceNotFoundException;
import com.arenacode.arenacode.platform.exception.TooManyRequestsException;
import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import com.arenacode.arenacode.submission.domain.Submission;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recebe e consulta submissões (RF04, issue #38). A submissão é gravada {@code QUEUED} e avaliada
 * depois pelo worker (ADR 0006); aqui não se executa código.
 */
@Service
public class SubmissionService {

  private static final String SUBMISSION = "Submission";
  private static final String MATCH = "Match";

  private final SubmissionRepository submissionRepository;
  private final MatchGate matchGate;
  private final SubmissionProperties properties;
  private final Clock clock;

  public SubmissionService(
      SubmissionRepository submissionRepository,
      MatchGate matchGate,
      SubmissionProperties properties,
      Clock clock) {
    this.submissionRepository = submissionRepository;
    this.matchGate = matchGate;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Coloca a submissão na fila. Com chave de idempotência já usada pelo mesmo usuário, devolve a
   * submissão existente sem criar outra (RF04.7).
   */
  @Transactional
  public SubmissionReceipt submit(SubmitCommand command) {
    Instant now = clock.instant();
    if (command.idempotencyKey() != null) {
      Optional<Submission> existing =
          submissionRepository.findByUserIdAndIdempotencyKey(
              command.userId(), command.idempotencyKey());
      if (existing.isPresent()) {
        if (!existing.get().getMatchId().equals(command.matchId())) {
          throw new ConflictException("Idempotency-Key was already used for another submission");
        }
        return new SubmissionReceipt(existing.get(), false);
      }
    }

    ensureLanguageSupported(command.language());
    ensureSourceWithinLimit(command.sourceCode());
    UUID problemId = authorize(command, now);
    ensureMinInterval(command, now);

    Submission submission =
        Submission.submit(
            command.matchId(),
            command.userId(),
            problemId,
            command.language(),
            command.sourceCode(),
            command.idempotencyKey(),
            now);
    Submission saved;
    try {
      saved = submissionRepository.save(submission);
    } catch (DataIntegrityViolationException e) {
      // Duas requisições simultâneas com a mesma chave: a outra venceu e o cliente pode repetir.
      throw new ConflictException(
          "A submission with this Idempotency-Key was created concurrently; retry the request");
    }
    matchGate.recordSubmissionReceived(command.matchId(), command.userId(), now);
    return new SubmissionReceipt(saved, true);
  }

  /**
   * Estado e resultado da submissão, somente para o dono, com a saída do compilador quando a
   * avaliação a produziu.
   */
  @Transactional(readOnly = true)
  public SubmissionView getSubmission(UUID submissionId, UUID userId) {
    Submission submission =
        submissionRepository
            .findById(submissionId)
            .filter(found -> found.isOwnedBy(userId))
            .orElseThrow(() -> new ResourceNotFoundException(SUBMISSION, submissionId.toString()));
    return new SubmissionView(
        submission, submissionRepository.findCompilerOutput(submissionId).orElse(null));
  }

  private static void ensureLanguageSupported(ProgrammingLanguage language) {
    if (!language.isSupported()) {
      String supported =
          Arrays.stream(ProgrammingLanguage.values())
              .filter(ProgrammingLanguage::isSupported)
              .map(Enum::name)
              .collect(Collectors.joining(", "));
      throw new BusinessRuleViolationException(
          "Language " + language + " is not supported yet; supported languages: " + supported);
    }
  }

  private void ensureSourceWithinLimit(String sourceCode) {
    long limit = properties.maxSourceSize().toBytes();
    if (sourceCode.getBytes(StandardCharsets.UTF_8).length > limit) {
      throw new BusinessRuleViolationException(
          "Source code exceeds the limit of " + limit + " bytes");
    }
  }

  /** Só jogadores da partida ativa e dentro do tempo; devolve o problema da partida. */
  private UUID authorize(SubmitCommand command, Instant now) {
    MatchGate.MatchAccess access =
        matchGate
            .lockForSubmission(command.matchId(), command.userId(), now)
            .orElseThrow(() -> matchNotFound(command.matchId()));
    if (!access.player()) {
      if (access.privateMatch()) {
        throw matchNotFound(command.matchId());
      }
      throw new ConflictException("Only players of this match can submit");
    }
    if (!access.acceptingSubmissions()) {
      throw new ConflictException("Match is not accepting submissions");
    }
    return access.problemId();
  }

  private void ensureMinInterval(SubmitCommand command, Instant now) {
    Optional<Instant> nextAllowed =
        submissionRepository
            .findLastSubmittedAt(command.matchId(), command.userId())
            .map(last -> last.plus(properties.minInterval()))
            .filter(now::isBefore);
    if (nextAllowed.isPresent()) {
      throw new TooManyRequestsException(
          "Wait before submitting again", Duration.between(now, nextAllowed.get()));
    }
  }

  private static ResourceNotFoundException matchNotFound(UUID matchId) {
    return new ResourceNotFoundException(MATCH, matchId.toString());
  }

  /** Pedido de submissão; {@code idempotencyKey} é opcional. */
  public record SubmitCommand(
      UUID userId,
      UUID matchId,
      ProgrammingLanguage language,
      String sourceCode,
      String idempotencyKey) {}

  /**
   * Submissão gravada e se ela foi criada agora ({@code false} quando a chave de idempotência
   * devolveu uma existente).
   */
  public record SubmissionReceipt(Submission submission, boolean created) {}

  /**
   * Submissão vista pelo dono.
   *
   * @param compilerOutput saída do compilador, truncada; {@code null} antes da avaliação ou quando
   *     o compilador não escreveu nada
   */
  public record SubmissionView(Submission submission, String compilerOutput) {}
}
