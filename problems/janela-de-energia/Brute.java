import java.util.Scanner;

/** Força bruta independente: testa todo par (início, fim) com soma recalculada, O(N³). */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int n = in.nextInt();
    long capacity = in.nextLong();
    long[] usage = new long[n];
    for (int i = 0; i < n; i++) {
      usage[i] = in.nextLong();
    }
    int bestLength = 0;
    int bestStart = 0;
    for (int length = n; length >= 1 && bestLength == 0; length--) {
      for (int start = 0; start + length <= n; start++) {
        long sum = 0;
        for (int i = start; i < start + length; i++) {
          sum += usage[i];
        }
        if (sum <= capacity) {
          bestLength = length;
          bestStart = start + 1;
          break;
        }
      }
    }
    System.out.println(bestLength + " " + bestStart);
  }
}
