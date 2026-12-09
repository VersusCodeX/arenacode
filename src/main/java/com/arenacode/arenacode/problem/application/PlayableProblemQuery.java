package com.arenacode.arenacode.problem.application;

import com.arenacode.arenacode.problem.adapter.out.persistence.ProblemRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta pública do módulo problem para outros módulos: problemas que podem ser usados em
 * partidas, ou seja, publicados e com pelo menos um caso de teste privado habilitado (RF02).
 */
@Service
public class PlayableProblemQuery {

  private final ProblemRepository problemRepository;

  public PlayableProblemQuery(ProblemRepository problemRepository) {
    this.problemRepository = problemRepository;
  }

  @Transactional(readOnly = true)
  public Optional<UUID> pickRandomPlayableProblemId() {
    return problemRepository.findRandomPlayableProblemId();
  }
}
