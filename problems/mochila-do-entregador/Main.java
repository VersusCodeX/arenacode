import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.StringTokenizer;

/**
 * Solução de referência: como W chega a 10^9, a tabela é sobre a gorjeta. lighter[g] é o menor
 * peso que soma exatamente g moedas; a resposta é o maior g com lighter[g] ≤ W. O(N · soma v).
 */
public class Main {
  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    StringTokenizer first = new StringTokenizer(in.readLine());
    int n = Integer.parseInt(first.nextToken());
    long capacity = Long.parseLong(first.nextToken());
    long[] weight = new long[n];
    int[] tip = new int[n];
    int totalTips = 0;
    for (int i = 0; i < n; i++) {
      StringTokenizer line = new StringTokenizer(in.readLine());
      weight[i] = Long.parseLong(line.nextToken());
      tip[i] = Integer.parseInt(line.nextToken());
      totalTips += tip[i];
    }

    long[] lighter = new long[totalTips + 1];
    Arrays.fill(lighter, Long.MAX_VALUE);
    lighter[0] = 0;
    for (int i = 0; i < n; i++) {
      for (int g = totalTips; g >= tip[i]; g--) {
        if (lighter[g - tip[i]] != Long.MAX_VALUE) {
          lighter[g] = Math.min(lighter[g], lighter[g - tip[i]] + weight[i]);
        }
      }
    }
    for (int g = totalTips; g >= 0; g--) {
      if (lighter[g] <= capacity) {
        System.out.println(g);
        return;
      }
    }
  }
}
