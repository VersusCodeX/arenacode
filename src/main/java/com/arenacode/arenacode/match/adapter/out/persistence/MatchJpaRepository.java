package com.arenacode.arenacode.match.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MatchJpaRepository extends JpaRepository<MatchJpaEntity, UUID> {

  @EntityGraph(attributePaths = "players")
  Optional<MatchJpaEntity> findWithPlayersById(UUID id);

  /** Usa a coluna {@code in_progress}, mantida por trigger e não mapeada (V7). */
  @Query(
      value = "SELECT EXISTS (SELECT 1 FROM match_players WHERE user_id = :userId AND in_progress)",
      nativeQuery = true)
  boolean existsInProgressByUserId(@Param("userId") UUID userId);
}
