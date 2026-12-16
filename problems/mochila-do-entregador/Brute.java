import java.util.Scanner;

/** Força bruta independente: testa todos os 2^N subconjuntos de pacotes. */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int n = in.nextInt();
    long capacity = in.nextLong();
    long[] weight = new long[n];
    long[] tip = new long[n];
    for (int i = 0; i < n; i++) {
      weight[i] = in.nextLong();
      tip[i] = in.nextLong();
    }
    long best = 0;
    for (long mask = 0; mask < (1L << n); mask++) {
      long totalWeight = 0;
      long totalTip = 0;
      for (int i = 0; i < n; i++) {
        if ((mask >> i & 1) == 1) {
          totalWeight += weight[i];
          totalTip += tip[i];
        }
      }
      if (totalWeight <= capacity) {
        best = Math.max(best, totalTip);
      }
    }
    System.out.println(best);
  }
}
