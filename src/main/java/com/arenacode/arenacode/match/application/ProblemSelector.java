package com.arenacode.arenacode.match.application;

import java.util.Optional;
import java.util.UUID;

/** Port de saída para escolher o problema de uma partida, implementado sobre o módulo problem. */
public interface ProblemSelector {

  /** Sorteia um problema que pode ser usado em partidas; vazio quando não há nenhum. */
  Optional<UUID> pickPlayableProblem();
}
