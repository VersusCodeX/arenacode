import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** Solução de referência: pilha com os modelos das caixas abertas, O(N). */
public class Main {
  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    int t = Integer.parseInt(in.readLine().trim());
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < t; i++) {
      out.append(check(in.readLine().trim())).append('\n');
    }
    System.out.print(out);
  }

  private static String check(String description) {
    char[] open = new char[description.length()];
    int size = 0;
    int depth = 0;
    for (int i = 0; i < description.length(); i++) {
      char c = description.charAt(i);
      if (c == '(' || c == '[' || c == '{') {
        open[size++] = c;
        depth = Math.max(depth, size);
      } else if (size == 0 || open[--size] != opening(c)) {
        return "ERRO " + (i + 1);
      }
    }
    return size == 0 ? "OK " + depth : "ERRO " + (description.length() + 1);
  }

  private static char opening(char closing) {
    return closing == ')' ? '(' : closing == ']' ? '[' : '{';
  }
}
