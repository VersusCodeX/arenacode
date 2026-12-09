package com.arenacode.arenacode.submission.application;

/**
 * Falha do sandbox em si, não do programa avaliado. O worker trata como falha de infraestrutura
 * (nova tentativa ou {@code SYSTEM_ERROR}). A mensagem nunca contém código-fonte nem dados de casos
 * de teste.
 */
public class SandboxException extends RuntimeException {

  public SandboxException(String message) {
    super(message);
  }

  public SandboxException(String message, Throwable cause) {
    super(message, cause);
  }
}
