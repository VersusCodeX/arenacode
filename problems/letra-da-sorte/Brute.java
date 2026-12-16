import java.util.Scanner;

/** Força bruta independente: para cada letra da palavra, procura uma letra livre no bilhete. */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    String word = in.next();
    int n = in.nextInt();
    for (int i = 0; i < n; i++) {
      String ticket = in.next();
      boolean[] used = new boolean[ticket.length()];
      int missing = 0;
      for (int w = 0; w < word.length(); w++) {
        boolean found = false;
        for (int t = 0; t < ticket.length() && !found; t++) {
          if (!used[t] && ticket.charAt(t) == word.charAt(w)) {
            used[t] = true;
            found = true;
          }
        }
        if (!found) {
          missing++;
        }
      }
      System.out.println(missing);
    }
  }
}
