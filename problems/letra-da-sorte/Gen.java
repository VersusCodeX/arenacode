import java.util.Random;
import java.util.TreeSet;

/**
 * Gerador: {@code java Gen.java <semente> <|P|> <N> <soma dos bilhetes> <letras do alfabeto>}.
 *
 * <p>Os tamanhos dos bilhetes são uma partição aleatória da soma. Um alfabeto menor aumenta a
 * chance de o bilhete ter as letras da palavra.
 */
public class Gen {
  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int wordLength = Integer.parseInt(args[1]);
    int n = Integer.parseInt(args[2]);
    int total = Integer.parseInt(args[3]);
    int alphabet = Integer.parseInt(args[4]);

    StringBuilder out = new StringBuilder();
    out.append(word(random, wordLength, alphabet)).append('\n').append(n).append('\n');
    TreeSet<Integer> cuts = new TreeSet<>();
    while (cuts.size() < n - 1) {
      cuts.add(1 + random.nextInt(total - 1));
    }
    cuts.add(total);
    int start = 0;
    for (int cut : cuts) {
      out.append(word(random, cut - start, alphabet)).append('\n');
      start = cut;
    }
    System.out.print(out);
  }

  private static String word(Random random, int length, int alphabet) {
    char[] letters = new char[length];
    for (int i = 0; i < length; i++) {
      letters[i] = (char) ('a' + random.nextInt(alphabet));
    }
    return new String(letters);
  }
}
