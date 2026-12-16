import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <R> <C> <% de estantes> <random|keys|snake>}.
 *
 * <p>{@code random}: estantes, portas, cartões e saídas espalhados. {@code keys}: três paredes de
 * portas A, B e C cortam o armazém, cada cartão fica antes da sua porta e as saídas no fim. {@code
 * snake}: um corredor em zigue-zague que percorre a grade inteira, com a saída no fim.
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int rows = Integer.parseInt(args[1]);
    int cols = Integer.parseInt(args[2]);
    int walls = Integer.parseInt(args[3]);
    String mode = args[4];

    char[][] grid = new char[rows][cols];
    if (mode.equals("snake")) {
      for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) {
          boolean gap = (r / 2) % 2 == 0 ? c == cols - 1 : c == 0;
          grid[r][c] = r % 2 == 0 || gap ? '.' : '#';
        }
      }
      grid[0][0] = 'S';
      int last = rows - 1 - (rows - 1) % 2;
      grid[last][(last / 2) % 2 == 0 ? cols - 1 : 0] = 'E';
    } else {
      for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) {
          int roll = random.nextInt(100);
          if (roll < walls) {
            grid[r][c] = '#';
          } else if (mode.equals("random") && roll < walls + 3) {
            grid[r][c] = "ABC".charAt(random.nextInt(3));
          } else {
            grid[r][c] = '.';
          }
        }
      }
      if (mode.equals("keys")) {
        int[] doorColumns = {cols / 4, cols / 2, 3 * cols / 4};
        for (int k = 0; k < 3; k++) {
          for (int r = 0; r < rows; r++) {
            grid[r][doorColumns[k]] = grid[r][doorColumns[k]] == '#' ? '#' : (char) ('A' + k);
          }
          int from = k == 0 ? 0 : doorColumns[k - 1] + 1;
          place(random, grid, (char) ('a' + k), from, doorColumns[k] - 1);
        }
        place(random, grid, 'S', 0, doorColumns[0] - 1);
        for (int e = 0; e < 3; e++) {
          place(random, grid, 'E', doorColumns[2] + 1, cols - 1);
        }
      } else {
        for (int k = 0; k < 3; k++) {
          place(random, grid, (char) ('a' + k), 0, cols - 1);
        }
        place(random, grid, 'S', 0, cols - 1);
        int exits = 1 + random.nextInt(3);
        for (int e = 0; e < exits; e++) {
          place(random, grid, 'E', 0, cols - 1);
        }
      }
    }

    StringBuilder out = new StringBuilder();
    out.append(rows).append(' ').append(cols).append('\n');
    for (char[] row : grid) {
      out.append(row).append('\n');
    }
    System.out.print(out);
  }

  /** Põe o caractere numa casa livre aleatória entre as colunas dadas. */
  private static void place(Random random, char[][] grid, char tile, int fromCol, int toCol) {
    while (true) {
      int r = random.nextInt(grid.length);
      int c = fromCol + random.nextInt(toCol - fromCol + 1);
      if (grid[r][c] == '.') {
        grid[r][c] = tile;
        return;
      }
    }
  }
}
