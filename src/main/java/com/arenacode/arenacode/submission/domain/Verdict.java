package com.arenacode.arenacode.submission.domain;

/** Veredito de uma execução no sandbox (RF04.4). */
public enum Verdict {
  ACCEPTED,
  WRONG_ANSWER,
  COMPILATION_ERROR,
  RUNTIME_ERROR,
  TIME_LIMIT_EXCEEDED,
  MEMORY_LIMIT_EXCEEDED,
  OUTPUT_LIMIT_EXCEEDED,
  SYSTEM_ERROR
}
