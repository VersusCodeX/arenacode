package com.arenacode.arenacode.submission.application;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;

/**
 * Porta do executor sandbox (ADR 0005, C4 "Sandbox Client"). Usada somente pelo worker: a API não
 * tem acesso ao Docker.
 *
 * <p>Cada chamada usa um container descartável. Falhas do próprio sandbox (Docker indisponível,
 * imagem ausente) lançam {@link SandboxException}; limites estourados pelo programa não são falhas,
 * e sim resultados.
 */
public interface SandboxClient {

  /** Compila o código-fonte. Não executa código do usuário. */
  CompilationOutcome compile(ProgrammingLanguage language, String sourceCode);

  /** Executa o programa compilado com a entrada de um caso de teste. */
  RunOutcome run(
      ProgrammingLanguage language, CompiledProgram program, String input, ResourceLimits limits);
}
