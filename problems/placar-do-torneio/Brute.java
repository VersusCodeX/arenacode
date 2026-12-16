import java.util.Scanner;

/** Força bruta independente: para cada registro, soma de novo todos os do mesmo jogador, O(N²). */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int n = in.nextInt();
    String[] names = new String[n];
    int[] points = new int[n];
    for (int i = 0; i < n; i++) {
      names[i] = in.next();
      points[i] = in.nextInt();
    }
    String champion = names[0];
    long best = total(names, points, names[0]);
    for (int i = 1; i < n; i++) {
      long total = total(names, points, names[i]);
      boolean better = total > best;
      boolean tieFirstAlphabetically = total == best && names[i].compareTo(champion) < 0;
      if (better || tieFirstAlphabetically) {
        champion = names[i];
        best = total;
      }
    }
    System.out.println(champion + " " + best);
  }

  private static long total(String[] names, int[] points, String name) {
    long sum = 0;
    for (int i = 0; i < names.length; i++) {
      if (names[i].equals(name)) {
        sum += points[i];
      }
    }
    return sum;
  }
}
