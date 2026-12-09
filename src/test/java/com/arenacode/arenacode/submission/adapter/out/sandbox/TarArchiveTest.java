package com.arenacode.arenacode.submission.adapter.out.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TarArchiveTest {

  @Test
  void shouldWriteUstarEntriesPaddedToBlocks() {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("input", "1 2\n".getBytes(StandardCharsets.UTF_8));
    entries.put("program.jar", new byte[600]);

    byte[] tar = TarArchive.of(entries);

    // cabeçalho + 1 bloco de dados, cabeçalho + 2 blocos de dados, 2 blocos de fim
    assertThat(tar).hasSize(512 * 7);
    assertThat(field(tar, 0, 100)).isEqualTo("input");
    assertThat(field(tar, 124, 12)).isEqualTo("00000000004");
    assertThat(field(tar, 257, 5)).isEqualTo("ustar");
    assertThat(tar[156]).isEqualTo((byte) '0');
    assertThat(new String(tar, 512, 4, StandardCharsets.UTF_8)).isEqualTo("1 2\n");
    assertThat(field(tar, 1024, 100)).isEqualTo("program.jar");
    assertThat(Long.parseLong(field(tar, 1024 + 124, 12), 8)).isEqualTo(600);
    assertThat(Arrays.copyOfRange(tar, 512 * 5, tar.length)).containsOnly(0);
  }

  @Test
  void headerChecksumShouldMatchTheUstarRule() {
    byte[] header = TarArchive.header("Main.java", 42);

    long expected = 0;
    for (int i = 0; i < header.length; i++) {
      expected += i >= 148 && i < 156 ? ' ' : header[i] & 0xFF;
    }
    assertThat(Long.parseLong(field(header, 148, 6), 8)).isEqualTo(expected);
  }

  @Test
  void shouldRejectPathsAndUnsafeNames() {
    assertThatThrownBy(() -> TarArchive.header("../etc/passwd", 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> TarArchive.header("dir/file", 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static String field(byte[] tar, int offset, int length) {
    String value = new String(tar, offset, length, StandardCharsets.US_ASCII);
    int end = value.indexOf('\0');
    return end < 0 ? value : value.substring(0, end);
  }
}
