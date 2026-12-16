import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <N> <peso máximo> <gorjeta máxima> <W em % do total>}.
 * Pesos e gorjetas uniformes; W é a porcentagem dada da soma dos pesos, limitada a [1, 10^9].
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    int maxWeight = Integer.parseInt(args[2]);
    int maxTip = Integer.parseInt(args[3]);
    int percent = Integer.parseInt(args[4]);

    long[] weight = new long[n];
    long total = 0;
    for (int i = 0; i < n; i++) {
      weight[i] = 1 + random.nextInt(maxWeight);
      total += weight[i];
    }
    long capacity = Math.max(1, Math.min(1_000_000_000L, total * percent / 100));
    StringBuilder out = new StringBuilder();
    out.append(n).append(' ').append(capacity).append('\n');
    for (int i = 0; i < n; i++) {
      out.append(weight[i]).append(' ').append(1 + random.nextInt(maxTip)).append('\n');
    }
    System.out.print(out);
  }
}
