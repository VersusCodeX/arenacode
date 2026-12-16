import java.util.Locale;
import java.util.Scanner;

/** Força bruta independente: filtra as letras e compara com o texto invertido. */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int t = Integer.parseInt(in.nextLine().trim());
    for (int i = 0; i < t; i++) {
      String letters = in.nextLine().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
      String reversed = new StringBuilder(letters).reverse().toString();
      System.out.println(letters.equals(reversed) ? "SIM" : "NAO");
    }
  }
}
