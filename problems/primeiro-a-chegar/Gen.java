import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <N> <K> <t máximo>}. Tempos de volta uniformes em
 * [1, t máximo]; com t máximo pequeno há muitos empates no mesmo instante.
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    int k = Integer.parseInt(args[2]);
    int maxLap = Integer.parseInt(args[3]);

    StringBuilder out = new StringBuilder();
    out.append(n).append(' ').append(k).append('\n');
    for (int i = 0; i < n; i++) {
      out.append(i == 0 ? "" : " ").append(1 + random.nextInt(maxLap));
    }
    System.out.println(out);
  }
}
