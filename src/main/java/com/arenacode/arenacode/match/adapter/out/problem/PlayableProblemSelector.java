package com.arenacode.arenacode.match.adapter.out.problem;

import com.arenacode.arenacode.match.application.ProblemSelector;
import com.arenacode.arenacode.problem.application.PlayableProblemQuery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa {@link ProblemSelector} pela interface pública do módulo problem. */
@Component
class PlayableProblemSelector implements ProblemSelector {

  private final PlayableProblemQuery playableProblemQuery;

  PlayableProblemSelector(PlayableProblemQuery playableProblemQuery) {
    this.playableProblemQuery = playableProblemQuery;
  }

  @Override
  public Optional<UUID> pickPlayableProblem() {
    return playableProblemQuery.pickRandomPlayableProblemId();
  }
}
