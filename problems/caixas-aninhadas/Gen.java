import java.util.Random;

/**
 * Gerador: {@code java Gen.java <semente> <T> <tamanho máximo> <valid|mixed|deep>}.
 *
 * <p>{@code valid}: descrições válidas aleatórias. {@code mixed}: metade válidas, metade com um
 * defeito (símbolo trocado, apagado ou acrescentado). {@code deep}: uma caixa dentro da outra até o
 * tamanho máximo; com tamanho ímpar sobra uma caixa aberta.
 */
public class Gen {
  private static final String OPEN = "([{";
  private static final String CLOSE = ")]}";
  private static final String ALL = "()[]{}";

  public static void main(String[] args) {
    Random random = new Random(Long.parseLong(args[0]));
    int t = Integer.parseInt(args[1]);
    int maxLength = Integer.parseInt(args[2]);
    String mode = args[3];

    StringBuilder out = new StringBuilder().append(t).append('\n');
    for (int i = 0; i < t; i++) {
      if (mode.equals("deep")) {
        out.append(deep(random, maxLength)).append('\n');
        continue;
      }
      int pairs = Math.max(1, (1 + random.nextInt(maxLength)) / 2);
      StringBuilder description = valid(random, pairs);
      if (mode.equals("mixed") && random.nextBoolean()) {
        corrupt(random, description);
      }
      out.append(description).append('\n');
    }
    System.out.print(out);
  }

  private static StringBuilder valid(Random random, int pairs) {
    StringBuilder description = new StringBuilder();
    char[] stack = new char[pairs];
    int size = 0;
    int opened = 0;
    while (opened < pairs || size > 0) {
      boolean open = opened < pairs && (size == 0 || random.nextInt(100) < 55);
      if (open) {
        int model = random.nextInt(3);
        stack[size++] = CLOSE.charAt(model);
        description.append(OPEN.charAt(model));
        opened++;
      } else {
        description.append(stack[--size]);
      }
    }
    return description;
  }

  private static void corrupt(Random random, StringBuilder description) {
    int position = random.nextInt(description.length());
    switch (random.nextInt(3)) {
      case 0 -> description.setCharAt(position, ALL.charAt(random.nextInt(ALL.length())));
      case 1 -> {
        if (description.length() > 1) {
          description.deleteCharAt(position);
        }
      }
      default -> description.insert(position, ALL.charAt(random.nextInt(ALL.length())));
    }
  }

  private static String deep(Random random, int length) {
    int half = length / 2;
    StringBuilder description = new StringBuilder(length);
    int[] models = new int[half + 1];
    for (int i = 0; i < half; i++) {
      models[i] = random.nextInt(3);
      description.append(OPEN.charAt(models[i]));
    }
    if (length % 2 == 1) {
      description.append(OPEN.charAt(random.nextInt(3)));
    }
    for (int i = half - 1; i >= 0; i--) {
      description.append(CLOSE.charAt(models[i]));
    }
    return description.toString();
  }
}
