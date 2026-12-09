package com.arenacode.arenacode.submission.application;

import java.util.Objects;

/**
 * Resultado da compilação.
 *
 * @param program programa compilado; {@code null} quando a compilação falhou
 * @param diagnostics saída do compilador, truncada; pode ser mostrada ao autor da submissão, pois
 *     não envolve casos de teste
 */
public record CompilationOutcome(CompiledProgram program, String diagnostics) {

  public CompilationOutcome {
    Objects.requireNonNull(diagnostics, "diagnostics must not be null");
  }

  public static CompilationOutcome succeeded(CompiledProgram program, String diagnostics) {
    return new CompilationOutcome(Objects.requireNonNull(program), diagnostics);
  }

  public static CompilationOutcome failed(String diagnostics) {
    return new CompilationOutcome(null, diagnostics);
  }

  public boolean succeeded() {
    return program != null;
  }
}
