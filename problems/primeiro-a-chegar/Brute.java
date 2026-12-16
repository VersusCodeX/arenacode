import java.util.PriorityQueue;
import java.util.Scanner;

/** Força bruta independente: simula as voltas uma a uma com uma fila de prioridade, O(K log N). */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int n = in.nextInt();
    int k = in.nextInt();
    long[] lap = new long[n];
    // Cada entrada é {instante da próxima volta, número do corredor}.
    PriorityQueue<long[]> next =
        new PriorityQueue<>((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
    for (int i = 0; i < n; i++) {
      lap[i] = in.nextLong();
      next.add(new long[] {lap[i], i});
    }
    long[] current = null;
    for (int count = 0; count < k; count++) {
      current = next.poll();
      next.add(new long[] {current[0] + lap[(int) current[1]], current[1]});
    }
    System.out.println(current[0] + " " + (current[1] + 1));
  }
}
