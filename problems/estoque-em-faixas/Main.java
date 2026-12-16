import java.io.IOException;
import java.io.InputStream;

/**
 * Solução de referência: vetor de diferenças para as entregas e somas de prefixo para as
 * perguntas, O(N + M + Q). Os totais passam de 2^31 e precisam de long.
 */
public class Main {
  private static final InputStream IN = System.in;
  private static final byte[] BUFFER = new byte[1 << 16];
  private static int length;
  private static int position;

  public static void main(String[] args) throws IOException {
    int n = nextInt();
    int m = nextInt();
    int q = nextInt();
    long[] difference = new long[n + 2];
    for (int i = 0; i < m; i++) {
      int left = nextInt();
      int right = nextInt();
      int value = nextInt();
      difference[left] += value;
      difference[right + 1] -= value;
    }
    long[] prefix = new long[n + 1];
    long shelf = 0;
    for (int i = 1; i <= n; i++) {
      shelf += difference[i];
      prefix[i] = prefix[i - 1] + shelf;
    }
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < q; i++) {
      int left = nextInt();
      int right = nextInt();
      out.append(prefix[right] - prefix[left - 1]).append('\n');
    }
    System.out.print(out);
  }

  private static int read() throws IOException {
    if (position == length) {
      length = IN.read(BUFFER, 0, BUFFER.length);
      position = 0;
      if (length <= 0) {
        return -1;
      }
    }
    return BUFFER[position++];
  }

  private static int nextInt() throws IOException {
    int c = read();
    while (c < '0' || c > '9') {
      c = read();
    }
    int value = 0;
    while (c >= '0' && c <= '9') {
      value = value * 10 + (c - '0');
      c = read();
    }
    return value;
  }
}
