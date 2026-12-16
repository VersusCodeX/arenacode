import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <N> <M> <Q> <random|max>}.
 *
 * <p>{@code random}: faixas e valores aleatórios. {@code max}: toda entrega cobre 1..N com V =
 * 10000 e toda pergunta é 1..N, o maior total possível (2 × 10^14).
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    int m = Integer.parseInt(args[2]);
    int q = Integer.parseInt(args[3]);
    boolean max = args[4].equals("max");

    StringBuilder out = new StringBuilder();
    out.append(n).append(' ').append(m).append(' ').append(q).append('\n');
    for (int i = 0; i < m; i++) {
      if (max) {
        out.append(1).append(' ').append(n).append(' ').append(10_000).append('\n');
      } else {
        appendRange(out, random, n).append(' ').append(1 + random.nextInt(10_000)).append('\n');
      }
    }
    for (int i = 0; i < q; i++) {
      if (max) {
        out.append(1).append(' ').append(n).append('\n');
      } else {
        appendRange(out, random, n).append('\n');
      }
    }
    System.out.print(out);
  }

  private static StringBuilder appendRange(StringBuilder out, Random random, int n) {
    int a = 1 + random.nextInt(n);
    int b = 1 + random.nextInt(n);
    return out.append(Math.min(a, b)).append(' ').append(Math.max(a, b));
  }
}
