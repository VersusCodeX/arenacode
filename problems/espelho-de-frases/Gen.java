import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <T> <tamanho-máximo> <palin|near|mix>}.
 *
 * <p>{@code palin}: frases espelhadas com caixa, espaços e pontuação aleatórios. {@code near}: uma
 * letra trocada em frases espelhadas. {@code mix}: espelhadas, quase espelhadas e aleatórias.
 */
public class Gen {
  private static final String NOISE = " ,.;:!?-'\"()0123456789@#$%&*+=/~";

  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int t = Integer.parseInt(args[1]);
    int maxLength = Integer.parseInt(args[2]);
    String mode = args[3];

    StringBuilder out = new StringBuilder().append(t).append('\n');
    for (int i = 0; i < t; i++) {
      String kind = mode;
      if (mode.equals("mix")) {
        kind = new String[] {"palin", "near", "random"}[random.nextInt(3)];
      }
      out.append(phrase(random, 1 + random.nextInt(maxLength), kind)).append('\n');
    }
    System.out.print(out);
  }

  private static String phrase(Random random, int length, String kind) {
    int letterCount = Math.max(1, length * 2 / 3);
    char[] letters = new char[letterCount];
    int alphabet = 1 + random.nextInt(26);
    for (int i = 0; i < letterCount; i++) {
      letters[i] = (char) ('a' + random.nextInt(alphabet));
    }
    if (!kind.equals("random")) {
      for (int i = 0; i < letterCount / 2; i++) {
        letters[letterCount - 1 - i] = letters[i];
      }
    }
    if (kind.equals("near") && letterCount > 1) {
      int position = random.nextInt(letterCount);
      letters[position] = (char) ('a' + (letters[position] - 'a' + 1 + random.nextInt(25)) % 26);
    }

    List<Character> chars = new ArrayList<>();
    for (char letter : letters) {
      chars.add(random.nextBoolean() ? Character.toUpperCase(letter) : letter);
    }
    for (int i = letterCount; i < length; i++) {
      chars.add(random.nextInt(chars.size() + 1), NOISE.charAt(random.nextInt(NOISE.length())));
    }
    StringBuilder phrase = new StringBuilder();
    for (char c : chars) {
      phrase.append(c);
    }
    if (phrase.charAt(0) == ' ') {
      phrase.setCharAt(0, '.');
    }
    if (phrase.charAt(phrase.length() - 1) == ' ') {
      phrase.setCharAt(phrase.length() - 1, '.');
    }
    return phrase.toString();
  }
}
