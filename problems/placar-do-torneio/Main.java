import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.StringTokenizer;

/** Solução de referência: soma por jogador numa tabela hash, O(N). */
public class Main {
  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    int n = Integer.parseInt(in.readLine().trim());
    Map<String, Long> totals = new HashMap<>();
    for (int i = 0; i < n; i++) {
      StringTokenizer line = new StringTokenizer(in.readLine());
      String name = line.nextToken();
      long points = Long.parseLong(line.nextToken());
      totals.merge(name, points, Long::sum);
    }
    String champion = null;
    long best = Long.MIN_VALUE;
    for (Map.Entry<String, Long> entry : totals.entrySet()) {
      long total = entry.getValue();
      if (total > best || (total == best && entry.getKey().compareTo(champion) < 0)) {
        champion = entry.getKey();
        best = total;
      }
    }
    System.out.println(champion + " " + best);
  }
}
