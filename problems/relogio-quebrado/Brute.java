import java.math.BigInteger;
import java.util.Scanner;

/** Força bruta independente: soma tudo em BigInteger, sem reduzir, e converte a cada ajuste. */
public class Main {
  public static void main(String[] args) {
    Scanner in = new Scanner(System.in);
    String[] start = in.next().split(":");
    BigInteger total =
        BigInteger.valueOf(
            Integer.parseInt(start[0]) * 3600
                + Integer.parseInt(start[1]) * 60
                + Integer.parseInt(start[2]));
    int n = in.nextInt();
    BigInteger day = BigInteger.valueOf(86_400);
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < n; i++) {
      String sign = in.next();
      BigInteger seconds = new BigInteger(in.next());
      total = sign.equals("+") ? total.add(seconds) : total.subtract(seconds);
      int now = total.mod(day).intValueExact();
      int hours = now / 3600;
      int minutes = (now - hours * 3600) / 60;
      int secs = now - hours * 3600 - minutes * 60;
      out.append(two(hours)).append(':').append(two(minutes)).append(':').append(two(secs));
      out.append('\n');
    }
    System.out.print(out);
  }

  private static String two(int value) {
    return value < 10 ? "0" + value : String.valueOf(value);
  }
}
