package com.arenacode.arenacode.submission.adapter.in.web;

import com.arenacode.arenacode.submission.application.SubmissionService;
import com.arenacode.arenacode.submission.application.SubmissionService.SubmissionReceipt;
import com.arenacode.arenacode.submission.application.SubmissionService.SubmitCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Submissões de código (RF04). A criação responde {@code 202 Accepted}: a avaliação é assíncrona e
 * o estado é consultado em {@code GET /api/v1/submissions/{id}}.
 */
@RestController
@RequestMapping("/api/v1/submissions")
public class SubmissionController {

  /** 1 a 100 caracteres ASCII visíveis. */
  private static final String IDEMPOTENCY_KEY_PATTERN = "[\\x21-\\x7E]{1,100}";

  private final SubmissionService submissionService;

  public SubmissionController(SubmissionService submissionService) {
    this.submissionService = submissionService;
  }

  /**
   * Coloca a submissão na fila. Repetir a requisição com o mesmo {@code Idempotency-Key} devolve a
   * submissão já criada, com {@code 200}.
   */
  @PostMapping
  public ResponseEntity<SubmissionResponse> submit(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader(name = "Idempotency-Key", required = false)
          @Pattern(regexp = IDEMPOTENCY_KEY_PATTERN)
          String idempotencyKey,
      @Valid @RequestBody CreateSubmissionRequest request) {
    SubmissionReceipt receipt =
        submissionService.submit(
            new SubmitCommand(
                userId(jwt),
                request.matchId(),
                request.language(),
                request.sourceCode(),
                idempotencyKey));
    SubmissionResponse body = SubmissionResponse.from(receipt.submission());
    if (!receipt.created()) {
      return ResponseEntity.ok(body);
    }
    return ResponseEntity.status(HttpStatus.ACCEPTED)
        .location(URI.create("/api/v1/submissions/" + body.id()))
        .body(body);
  }

  @GetMapping("/{submissionId}")
  public SubmissionResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID submissionId) {
    return SubmissionResponse.from(submissionService.getSubmission(submissionId, userId(jwt)));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
