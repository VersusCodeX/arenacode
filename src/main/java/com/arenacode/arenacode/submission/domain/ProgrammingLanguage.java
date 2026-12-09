package com.arenacode.arenacode.submission.domain;

/**
 * Linguagens de submissão (RF04.1, RNF08.4). Na Fase 1 só Java 21 é aceita; as demais entram com o
 * sandbox de cada uma.
 */
public enum ProgrammingLanguage {
  JAVA_21(true),
  PYTHON_3(false),
  JAVASCRIPT_NODE(false),
  C_17(false);

  private final boolean supported;

  ProgrammingLanguage(boolean supported) {
    this.supported = supported;
  }

  public boolean isSupported() {
    return supported;
  }
}
