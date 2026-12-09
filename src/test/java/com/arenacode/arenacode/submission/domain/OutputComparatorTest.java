package com.arenacode.arenacode.submission.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OutputComparatorTest {

  @ParameterizedTest(name = "[{index}] {2}")
  @CsvSource(
      delimiter = '|',
      value = {
        "1 2\\n3\\n|1 2\\n3\\n|identical",
        "1 2\\n3|1 2\\n3\\n\\n\\n|trailing blank lines",
        "1 2\\n3\\n|1 2   \\n3\\t\\n|trailing spaces",
        "1 2\\n3\\n|1 2\\r\\n3\\r\\n|CRLF",
        "|\\n\\n|empty expected"
      })
  void shouldIgnoreTrailingWhitespace(String expected, String actual, String description) {
    assertThat(OutputComparator.matches(unescape(expected), unescape(actual))).isTrue();
  }

  @ParameterizedTest(name = "[{index}] {2}")
  @CsvSource(
      delimiter = '|',
      value = {
        "1 2\\n3\\n|1  2\\n3\\n|inner spaces",
        "1 2\\n3\\n|'  1 2\\n3\\n'|leading spaces",
        "1 2\\n3\\n|1 2\\n\\n3\\n|blank line in the middle",
        "1 2\\n3\\n|1 2\\n|missing line",
        "abc|ABC|case",
        "1|\\n|empty actual"
      })
  void shouldRejectOtherDifferences(String expected, String actual, String description) {
    assertThat(OutputComparator.matches(unescape(expected), unescape(actual))).isFalse();
  }

  private static String unescape(String value) {
    if (value == null) {
      return "";
    }
    return value.replace("\\n", "\n").replace("\\r", "\r").replace("\\t", "\t");
  }
}
