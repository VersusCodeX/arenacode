package com.arenacode.arenacode.submission.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Compara a saída do programa com a saída esperada de um caso de teste.
 *
 * <p>Ignora espaços no fim de cada linha, a diferença entre {@code \r\n} e {@code \n} e linhas
 * vazias no fim. O resto precisa ser idêntico.
 */
public final class OutputComparator {

  private OutputComparator() {}

  public static boolean matches(String expected, String actual) {
    return normalize(expected).equals(normalize(actual));
  }

  private static List<String> normalize(String text) {
    List<String> lines = new ArrayList<>();
    for (String line : text.split("\n", -1)) {
      lines.add(line.stripTrailing());
    }
    while (!lines.isEmpty() && lines.getLast().isEmpty()) {
      lines.removeLast();
    }
    return lines;
  }
}
