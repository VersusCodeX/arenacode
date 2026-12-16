import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** Solução de referência: dois ponteiros que pulam o que não é letra, O(tamanho). */
public class Main {
  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    int t = Integer.parseInt(in.readLine().trim());
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < t; i++) {
      out.append(mirrored(in.readLine()) ? "SIM" : "NAO").append('\n');
    }
    System.out.print(out);
  }

  private static boolean mirrored(String phrase) {
    int left = 0;
    int right = phrase.length() - 1;
    while (true) {
      while (left < right && !isLetter(phrase.charAt(left))) {
        left++;
      }
      while (left < right && !isLetter(phrase.charAt(right))) {
        right--;
      }
      if (left >= right) {
        return true;
      }
      if (lower(phrase.charAt(left)) != lower(phrase.charAt(right))) {
        return false;
      }
      left++;
      right--;
    }
  }

  private static boolean isLetter(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }

  private static char lower(char c) {
    return c >= 'A' && c <= 'Z' ? (char) (c - 'A' + 'a') : c;
  }
}
