import java.util.Arrays;
import java.util.Scanner;

/**
 * Força bruta independente: relaxa todas as transições entre estados (linha, coluna, cartões) até
 * nenhuma distância melhorar, como Bellman-Ford. O(estados² ) no pior caso.
 */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    int rows = in.nextInt();
    int cols = in.nextInt();
    String[] grid = new String[rows];
    for (int r = 0; r < rows; r++) {
      grid[r] = in.next();
    }
    final int infinity = Integer.MAX_VALUE;
    int[][][] best = new int[rows][cols][8];
    for (int[][] row : best) {
      for (int[] cell : row) {
        Arrays.fill(cell, infinity);
      }
    }
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        if (grid[r].charAt(c) == 'S') {
          best[r][c][0] = 0;
        }
      }
    }
    boolean changed = true;
    while (changed) {
      changed = false;
      for (int r = rows - 1; r >= 0; r--) {
        for (int c = cols - 1; c >= 0; c--) {
          for (int keys = 0; keys < 8; keys++) {
            if (best[r][c][keys] == infinity) {
              continue;
            }
            int[][] moves = {{r - 1, c}, {r + 1, c}, {r, c - 1}, {r, c + 1}};
            for (int[] move : moves) {
              int nr = move[0];
              int nc = move[1];
              if (nr < 0 || nr >= rows || nc < 0 || nc >= cols) {
                continue;
              }
              char tile = grid[nr].charAt(nc);
              if (tile == '#') {
                continue;
              }
              if ("ABC".indexOf(tile) >= 0 && (keys & (1 << "ABC".indexOf(tile))) == 0) {
                continue;
              }
              int nextKeys = "abc".indexOf(tile) >= 0 ? keys | (1 << "abc".indexOf(tile)) : keys;
              if (best[r][c][keys] + 1 < best[nr][nc][nextKeys]) {
                best[nr][nc][nextKeys] = best[r][c][keys] + 1;
                changed = true;
              }
            }
          }
        }
      }
    }
    int answer = infinity;
    for (int r = 0; r < rows; r++) {
      for (int c = 0; c < cols; c++) {
        if (grid[r].charAt(c) == 'E') {
          for (int keys = 0; keys < 8; keys++) {
            answer = Math.min(answer, best[r][c][keys]);
          }
        }
      }
    }
    System.out.println(answer == infinity ? -1 : answer);
  }
}
