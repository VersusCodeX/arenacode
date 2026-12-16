import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.StringTokenizer;

/**
 * Solução de referência: busca em largura sobre os estados (casa, cartões que a robô tem). São 8
 * combinações de cartões, então O(8 · R · C).
 */
public class Main {
  private static final int[] DR = {-1, 1, 0, 0};
  private static final int[] DC = {0, 0, -1, 1};

  public static void main(String[] args) throws IOException {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    StringTokenizer size = new StringTokenizer(in.readLine());
    int rows = Integer.parseInt(size.nextToken());
    int cols = Integer.parseInt(size.nextToken());
    char[][] grid = new char[rows][];
    int start = -1;
    for (int r = 0; r < rows; r++) {
      grid[r] = in.readLine().trim().toCharArray();
      for (int c = 0; c < cols; c++) {
        if (grid[r][c] == 'S') {
          start = r * cols + c;
        }
      }
    }

    int states = rows * cols * 8;
    int[] distance = new int[states];
    java.util.Arrays.fill(distance, -1);
    int[] queue = new int[states];
    int head = 0;
    int tail = 0;
    int first = start * 8;
    distance[first] = 0;
    queue[tail++] = first;
    while (head < tail) {
      int state = queue[head++];
      int cell = state / 8;
      int keys = state % 8;
      int r = cell / cols;
      int c = cell % cols;
      if (grid[r][c] == 'E') {
        System.out.println(distance[state]);
        return;
      }
      for (int d = 0; d < 4; d++) {
        int nr = r + DR[d];
        int nc = c + DC[d];
        if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) {
          continue;
        }
        char tile = grid[nr][nc];
        if (tile == '#' || (tile >= 'A' && tile <= 'C' && (keys & (1 << (tile - 'A'))) == 0)) {
          continue;
        }
        int nextKeys = tile >= 'a' && tile <= 'c' ? keys | (1 << (tile - 'a')) : keys;
        int next = (nr * cols + nc) * 8 + nextKeys;
        if (distance[next] < 0) {
          distance[next] = distance[state] + 1;
          queue[tail++] = next;
        }
      }
    }
    System.out.println(-1);
  }
}
