import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Gerador de casos: {@code java Gen.java <semente> <N> <jogadores> <random|tie>}.
 *
 * <p>{@code random}: pontos aleatórios. {@code tie}: todos os jogadores terminam com o mesmo total,
 * para exercitar o desempate alfabético.
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    int playerCount = Integer.parseInt(args[2]);
    String mode = args[3];

    Set<String> unique = new LinkedHashSet<>();
    while (unique.size() < playerCount) {
      int length = 1 + random.nextInt(10);
      StringBuilder name = new StringBuilder();
      for (int i = 0; i < length; i++) {
        name.append((char) ('a' + random.nextInt(26)));
      }
      unique.add(name.toString());
    }
    List<String> players = new ArrayList<>(unique);

    List<String> lines = new ArrayList<>(n);
    if (mode.equals("tie")) {
      // Cada jogador recebe pares (x, -x) e um registro final de 500: todos terminam com 500.
      int pairs = (n / playerCount - 1) / 2;
      for (String player : players) {
        for (int i = 0; i < pairs; i++) {
          int points = random.nextInt(2001) - 1000;
          lines.add(player + " " + points);
          lines.add(player + " " + (-points));
        }
        lines.add(player + " 500");
      }
    } else {
      for (int i = 0; i < n; i++) {
        lines.add(players.get(random.nextInt(playerCount)) + " " + (random.nextInt(2001) - 1000));
      }
    }
    Collections.shuffle(lines, random);

    StringBuilder out = new StringBuilder();
    out.append(lines.size()).append('\n');
    for (String line : lines) {
      out.append(line).append('\n');
    }
    System.out.print(out);
  }
}
