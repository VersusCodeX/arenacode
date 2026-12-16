import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <N> <small|big|mixed|plus>}.
 *
 * <p>{@code small}: ajustes de até 200000 s. {@code big}: até 10^18. {@code mixed}: os dois. {@code
 * plus}: só adiantamentos próximos de 10^18, para estourar quem acumula a soma em 64 bits.
 */
public class Gen {
  private static final long MAX = 1_000_000_000_000_000_000L;

  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int n = Integer.parseInt(args[1]);
    String mode = args[2];

    int start = random.nextInt(86_400);
    StringBuilder out = new StringBuilder();
    out.append(String.format("%02d:%02d:%02d%n", start / 3600, start / 60 % 60, start % 60));
    out.append(n).append('\n');
    for (int i = 0; i < n; i++) {
      boolean big = mode.equals("big") || mode.equals("plus") || (mode.equals("mixed") && random.nextBoolean());
      long seconds;
      if (mode.equals("plus")) {
        seconds = MAX - random.nextInt(1_000_000);
      } else if (big) {
        seconds = Math.floorMod(random.nextLong(), MAX + 1);
      } else {
        seconds = random.nextInt(200_001);
      }
      char sign = mode.equals("plus") || random.nextBoolean() ? '+' : '-';
      out.append(sign).append(' ').append(seconds).append('\n');
    }
    System.out.print(out);
  }
}
