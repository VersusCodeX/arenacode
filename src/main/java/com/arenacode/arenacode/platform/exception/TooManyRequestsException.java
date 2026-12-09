package com.arenacode.arenacode.platform.exception;

import java.time.Duration;
import java.util.Objects;

/** Limite de frequência atingido (HTTP 429). {@code retryAfter} vira o cabeçalho Retry-After. */
public class TooManyRequestsException extends RuntimeException {

  private final Duration retryAfter;

  public TooManyRequestsException(String message, Duration retryAfter) {
    super(message);
    this.retryAfter = Objects.requireNonNull(retryAfter, "retryAfter must not be null");
  }

  public Duration getRetryAfter() {
    return retryAfter;
  }
}
