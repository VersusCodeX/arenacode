package com.arenacode.arenacode.submission.adapter.out.sandbox;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Monta um arquivo {@code tar} (ustar) com arquivos regulares, enviado ao container pelo {@code
 * stdin}. Assim nenhum arquivo do worker é montado no container.
 */
final class TarArchive {

  private static final int BLOCK = 512;

  private TarArchive() {}

  /** Entradas na ordem do mapa; nomes ASCII simples, sem diretórios. */
  static byte[] of(Map<String, byte[]> entries) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    entries.forEach(
        (name, content) -> {
          out.writeBytes(header(name, content.length));
          out.writeBytes(content);
          out.writeBytes(new byte[padding(content.length)]);
        });
    out.writeBytes(new byte[BLOCK * 2]);
    return out.toByteArray();
  }

  static byte[] header(String name, long size) {
    if (!name.matches("[A-Za-z0-9._-]{1,100}")) {
      throw new IllegalArgumentException("Invalid tar entry name");
    }
    byte[] header = new byte[BLOCK];
    ascii(header, 0, name);
    octal(header, 100, 8, 0644);
    octal(header, 108, 8, 0);
    octal(header, 116, 8, 0);
    octal(header, 124, 12, size);
    octal(header, 136, 12, 0);
    header[156] = '0';
    ascii(header, 257, "ustar");
    ascii(header, 263, "00");
    for (int i = 148; i < 156; i++) {
      header[i] = ' ';
    }
    long checksum = 0;
    for (byte b : header) {
      checksum += b & 0xFF;
    }
    ascii(header, 148, String.format("%06o", checksum));
    header[154] = 0;
    header[155] = ' ';
    return header;
  }

  private static int padding(int size) {
    int remainder = size % BLOCK;
    return remainder == 0 ? 0 : BLOCK - remainder;
  }

  private static void octal(byte[] header, int offset, int length, long value) {
    ascii(header, offset, String.format("%0" + (length - 1) + "o", value));
  }

  private static void ascii(byte[] header, int offset, String value) {
    byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
    System.arraycopy(bytes, 0, header, offset, bytes.length);
  }
}
