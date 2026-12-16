import java.util.Scanner;

/** Força bruta independente: aplica cada entrega e soma cada pergunta prateleira a prateleira. */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int n = in.nextInt();
    int m = in.nextInt();
    int q = in.nextInt();
    long[] shelves = new long[n + 1];
    for (int i = 0; i < m; i++) {
      int left = in.nextInt();
      int right = in.nextInt();
      int value = in.nextInt();
      for (int s = left; s <= right; s++) {
        shelves[s] += value;
      }
    }
    for (int i = 0; i < q; i++) {
      int left = in.nextInt();
      int right = in.nextInt();
      long total = 0;
      for (int s = left; s <= right; s++) {
        total += shelves[s];
      }
      System.out.println(total);
    }
  }
}
