package com.arenacode.arenacode.match.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface MatchJpaRepository extends JpaRepository<MatchJpaEntity, UUID> {

  @EntityGraph(attributePaths = "players")
  Optional<MatchJpaEntity> findWithPlayersById(UUID id);
}
