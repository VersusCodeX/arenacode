package com.arenacode.arenacode.platform.exception;

import com.arenacode.arenacode.identity.application.AccountDisabledException;
import com.arenacode.arenacode.identity.application.AuthenticationException;
import com.arenacode.arenacode.identity.application.EmailAlreadyExistsException;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed");
    problemDetail.setTitle("Validation failed");
    return ResponseEntity.badRequest().body(problemDetail);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
    problemDetail.setTitle("Authentication failed");
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problemDetail);
  }

  @ExceptionHandler(AccountDisabledException.class)
  public ResponseEntity<ProblemDetail> handleAccountDisabled(AccountDisabledException ex) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
    problemDetail.setTitle("Account disabled");
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problemDetail);
  }

  @ExceptionHandler(EmailAlreadyExistsException.class)
  public ResponseEntity<ProblemDetail> handleEmailAlreadyExists(EmailAlreadyExistsException ex) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    problemDetail.setTitle("Email already exists");
    problemDetail.setType(URI.create("https://arenacode.dev/email-already-exists"));
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail);
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ProblemDetail> handleResourceNotFound(ResourceNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "Resource not found", "resource-not-found", ex);
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ProblemDetail> handleConflict(ConflictException ex) {
    return problem(HttpStatus.CONFLICT, "Conflict", "conflict", ex);
  }

  @ExceptionHandler(BusinessRuleViolationException.class)
  public ResponseEntity<ProblemDetail> handleBusinessRuleViolation(
      BusinessRuleViolationException ex) {
    return problem(
        HttpStatus.UNPROCESSABLE_CONTENT, "Business rule violation", "business-rule-violation", ex);
  }

  @ExceptionHandler(TooManyRequestsException.class)
  public ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex) {
    // Retry-After em segundos inteiros, arredondado para cima (RFC 9110).
    long seconds = Math.max(1, (ex.getRetryAfter().toMillis() + 999) / 1000);
    ResponseEntity<ProblemDetail> response =
        problem(HttpStatus.TOO_MANY_REQUESTS, "Too many requests", "too-many-requests", ex);
    return ResponseEntity.status(response.getStatusCode())
        .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
        .body(response.getBody());
  }

  /** Problem Details no formato documentado em docs/api/openapi.md. */
  private static ResponseEntity<ProblemDetail> problem(
      HttpStatus status, String title, String type, RuntimeException ex) {
    ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
    problemDetail.setTitle(title);
    problemDetail.setType(URI.create("https://arenacode.dev/problems/" + type));
    problemDetail.setProperty("timestamp", Instant.now());
    return ResponseEntity.status(status).body(problemDetail);
  }

  @ExceptionHandler(IllegalStateException.class)
  public ResponseEntity<ProblemDetail> handleIllegalState(IllegalStateException ex) {
    ProblemDetail problemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");
    problemDetail.setTitle("Internal error");
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problemDetail);
  }
}
