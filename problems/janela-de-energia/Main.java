import java.io.IOException;
import java.io.InputStream;

/**
 * Solução de referência: dois ponteiros. Como o consumo nunca é negativo, ao avançar o fim da
 * janela o início só precisa avançar também. O(N).
 */
public class Main {
  private static final InputStream IN = System.in;
  private static final byte[] BUFFER = new byte[1 << 16];
  private static int length;
  private static int position;

  public static void main(String[] args) throws IOException {
    int n = nextInt();
    long capacity = nextInt();
    int[] usage = new int[n];
    for (int i = 0; i < n; i++) {
      usage[i] = nextInt();
    }
    int bestLength = 0;
    int bestStart = 0;
    long sum = 0;
    int left = 0;
    for (int right = 0; right < n; right++) {
      sum += usage[right];
      while (sum > capacity) {
        sum -= usage[left++];
      }
      int window = right - left + 1;
      if (window > bestLength) {
        bestLength = window;
        bestStart = left + 1;
      }
    }
    System.out.println(bestLength + " " + bestStart);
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
