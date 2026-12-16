import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * Solução de referência: guarda só os segundos do dia e reduz cada ajuste módulo 86400 antes de
 * somar, o que evita o estouro da soma acumulada.
 */
public class Main {
  private static final long DAY = 86_400;

  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    String[] start = in.readLine().trim().split(":");
    long now =
        Long.parseLong(start[0]) * 3600 + Long.parseLong(start[1]) * 60 + Long.parseLong(start[2]);
    int n = Integer.parseInt(in.readLine().trim());
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < n; i++) {
      String line = in.readLine().trim();
      long seconds = Long.parseLong(line.substring(1).trim()) % DAY;
      now = line.charAt(0) == '+' ? (now + seconds) % DAY : (now - seconds + DAY) % DAY;
      out.append(String.format("%02d:%02d:%02d%n", now / 3600, now / 60 % 60, now % 60));
    }
    System.out.print(out);
  }
}
