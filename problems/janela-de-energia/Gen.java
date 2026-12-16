import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <N> <a máximo> <B em % do total>}. Consumos uniformes
 * em [0, a máximo]; B é a porcentagem dada da soma de todos os consumos.
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    int maxUsage = Integer.parseInt(args[2]);
    int percent = Integer.parseInt(args[3]);

    int[] usage = new int[n];
    long total = 0;
    for (int i = 0; i < n; i++) {
      usage[i] = random.nextInt(maxUsage + 1);
      total += usage[i];
    }
    StringBuilder out = new StringBuilder();
    out.append(n).append(' ').append(total * percent / 100).append('\n');
    for (int i = 0; i < n; i++) {
      out.append(i == 0 ? "" : " ").append(usage[i]);
    }
    System.out.println(out);
  }
}
