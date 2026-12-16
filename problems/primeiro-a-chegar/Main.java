import java.io.IOException;
import java.io.InputStream;

/**
 * Solução de referência: busca binária no instante T. Até T são completadas soma(T / t_i) voltas;
 * a contagem para em K para não estourar 64 bits. O(N log(K · min t)).
 */
public class Main {
  private static final InputStream IN = System.in;
  private static final byte[] BUFFER = new byte[1 << 16];
  private static int length;
  private static int position;

  public static void main(String[] args) throws IOException {
    int n = nextInt();
    long k = nextInt();
    int[] lap = new int[n];
    int fastest = Integer.MAX_VALUE;
    for (int i = 0; i < n; i++) {
      lap[i] = nextInt();
      fastest = Math.min(fastest, lap[i]);
    }

    long low = 1;
    long high = fastest * k;
    while (low < high) {
      long middle = low + (high - low) / 2;
      if (laps(lap, middle, k) >= k) {
        high = middle;
      } else {
        low = middle + 1;
      }
    }

    long remaining = k - laps(lap, low - 1, k);
    for (int i = 0; i < n; i++) {
      if (low % lap[i] == 0 && --remaining == 0) {
        System.out.println(low + " " + (i + 1));
        return;
      }
    }
  }

  private static long laps(int[] lap, long time, long cap) {
    long total = 0;
    for (int t : lap) {
      total += time / t;
      if (total >= cap) {
        return cap;
      }
    }
    return total;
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
