package com.arenacode.arenacode.submission.application;

import java.util.Arrays;
import java.util.Objects;

/** Programa compilado pelo sandbox (para Java, um jar), opaco para o worker. */
public final class CompiledProgram {

  private final byte[] content;

  public CompiledProgram(byte[] content) {
    Objects.requireNonNull(content, "content must not be null");
    if (content.length == 0) {
      throw new IllegalArgumentException("content must not be empty");
    }
    this.content = content.clone();
  }

  public byte[] content() {
    return content.clone();
  }

  public int size() {
    return content.length;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof CompiledProgram program && Arrays.equals(content, program.content);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(content);
  }

  @Override
  public String toString() {
    return "CompiledProgram[" + content.length + " bytes]";
  }
}
