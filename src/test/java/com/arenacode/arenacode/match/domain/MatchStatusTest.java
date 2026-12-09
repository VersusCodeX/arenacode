package com.arenacode.arenacode.match.domain;

import static com.arenacode.arenacode.match.domain.MatchStatus.ACTIVE;
import static com.arenacode.arenacode.match.domain.MatchStatus.CANCELLED;
import static com.arenacode.arenacode.match.domain.MatchStatus.EXPIRED;
import static com.arenacode.arenacode.match.domain.MatchStatus.FINISHED;
import static com.arenacode.arenacode.match.domain.MatchStatus.FINISHING;
import static com.arenacode.arenacode.match.domain.MatchStatus.READY;
import static com.arenacode.arenacode.match.domain.MatchStatus.WAITING_FOR_PLAYERS;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MatchStatusTest {

  /** Tabela de transições válidas (RF03); qualquer par fora dela deve ser rejeitado. */
  private static final Map<MatchStatus, Set<MatchStatus>> VALID =
      Map.of(
          WAITING_FOR_PLAYERS, Set.of(READY, CANCELLED, EXPIRED),
          READY, Set.of(ACTIVE, CANCELLED, EXPIRED),
          ACTIVE, Set.of(FINISHING, CANCELLED),
          FINISHING, Set.of(FINISHED),
          FINISHED, Set.of(),
          CANCELLED, Set.of(),
          EXPIRED, Set.of());

  static Stream<Arguments> allPairs() {
    return Arrays.stream(MatchStatus.values())
        .flatMap(
            from ->
                Arrays.stream(MatchStatus.values())
                    .map(to -> Arguments.of(from, to, VALID.get(from).contains(to))));
  }

  @ParameterizedTest(name = "{0} -> {1}: {2}")
  @MethodSource("allPairs")
  void shouldAllowOnlyDocumentedTransitions(MatchStatus from, MatchStatus to, boolean allowed) {
    assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
  }

  @Test
  void shouldMarkOnlyFinishedCancelledAndExpiredAsTerminal() {
    assertThat(Arrays.stream(MatchStatus.values()).filter(MatchStatus::isTerminal))
        .containsExactlyInAnyOrder(FINISHED, CANCELLED, EXPIRED);
  }
}
