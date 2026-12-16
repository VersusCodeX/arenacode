import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/** Solução de referência: conta cada letra da palavra e do bilhete, O(|P| + soma dos bilhetes). */
public class Main {
  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    int[] needed = count(in.readLine().trim());
    int n = Integer.parseInt(in.readLine().trim());
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < n; i++) {
      int[] available = count(in.readLine().trim());
      long missing = 0;
      for (int letter = 0; letter < 26; letter++) {
        missing += Math.max(0, needed[letter] - available[letter]);
      }
      out.append(missing).append('\n');
    }
    System.out.print(out);
  }

  private static int[] count(String word) {
    int[] counts = new int[26];
    for (int i = 0; i < word.length(); i++) {
      counts[word.charAt(i) - 'a']++;
    }
    return counts;
  }
}
