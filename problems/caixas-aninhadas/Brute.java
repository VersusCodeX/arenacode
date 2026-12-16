import java.util.Scanner;

/**
 * Força bruta independente: reduz cada prefixo apagando pares adjacentes "()", "[]" e "{}" até não
 * sobrar nenhum. O que resta são as caixas ainda abertas; se restar um fechamento, o erro está no
 * fim daquele prefixo. O(N³).
 */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int t = in.nextInt();
    for (int i = 0; i < t; i++) {
      System.out.println(check(in.next()));
    }
  }

  private static String check(String description) {
    int depth = 0;
    for (int k = 1; k <= description.length(); k++) {
      String rest = reduce(description.substring(0, k));
      if (rest.contains(")") || rest.contains("]") || rest.contains("}")) {
        return "ERRO " + k;
      }
      depth = Math.max(depth, rest.length());
    }
    return reduce(description).isEmpty() ? "OK " + depth : "ERRO " + (description.length() + 1);
  }

  private static String reduce(String text) {
    String previous;
    do {
      previous = text;
      text = text.replace("()", "").replace("[]", "").replace("{}", "");
    } while (!text.equals(previous));
    return text;
  }
}
