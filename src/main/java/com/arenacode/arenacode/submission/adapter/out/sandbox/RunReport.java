package com.arenacode.arenacode.submission.adapter.out.sandbox;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Última linha de {@code stderr} escrita pelo script {@code /opt/judge/run} da imagem:
 *
 * <pre>ARENACODE-RESULT exit=0 time_ms=37 memory_kb=27396 timed_out=0 oom=0</pre>
 *
 * <p>O script encerra todos os processos do programa antes de escrevê-la, então a última ocorrência
 * é a dele. Um programa só conseguiria forjar o relatório contra si mesmo; o veredicto depende da
 * saída, comparada no worker.
 *
 * @param memoryKb pico de memória; negativo quando o kernel não expõe {@code memory.peak}
 */
record RunReport(int exitCode, int timeMs, int memoryKb, boolean timedOut, boolean oom) {

  static final String MARKER = "ARENACODE-RESULT ";

  static Optional<RunReport> parse(byte[] stderr) {
    String text = new String(stderr, StandardCharsets.UTF_8);
    int start = text.lastIndexOf(MARKER);
    if (start < 0) {
      return Optional.empty();
    }
    Map<String, String> fields = new HashMap<>();
    for (String token : text.substring(start + MARKER.length()).strip().split("\\s+")) {
      int equals = token.indexOf('=');
      if (equals > 0) {
        fields.put(token.substring(0, equals), token.substring(equals + 1));
      }
    }
    try {
      return Optional.of(
          new RunReport(
              Integer.parseInt(fields.get("exit")),
              Integer.parseInt(fields.get("time_ms")),
              Integer.parseInt(fields.get("memory_kb")),
              "1".equals(fields.get("timed_out")),
              "1".equals(fields.get("oom"))));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  Integer measuredMemoryKb() {
    return memoryKb < 0 ? null : memoryKb;
  }
}
