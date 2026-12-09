package com.arenacode.arenacode.match.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MatchJpaRepository extends JpaRepository<MatchJpaEntity, UUID> {

  @EntityGraph(attributePaths = "players")
  Optional<MatchJpaEntity> findWithPlayersById(UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT m FROM MatchJpaEntity m WHERE m.id = :id")
  Optional<MatchJpaEntity> findByIdForUpdate(@Param("id") UUID id);

  @Lock(LockModeType.PESSIMISTIC_READ)
  @Query("SELECT m FROM MatchJpaEntity m WHERE m.id = :id")
  Optional<MatchJpaEntity> findByIdForShare(@Param("id") UUID id);

  @Query(
      value = "SELECT id FROM matches WHERE status = 'ACTIVE' ORDER BY started_at LIMIT :limit",
      nativeQuery = true)
  List<UUID> findActiveIds(@Param("limit") int limit);

  /** Salas aguardando oponente desde antes de um corte, ou completas desde antes de outro. */
  @Query(
      value =
          """
          SELECT m.id FROM matches m
          WHERE (m.status = 'WAITING_FOR_PLAYERS' AND m.created_at <= :waitingCreatedBefore)
             OR (m.status = 'READY'
                 AND (SELECT max(p.joined_at) FROM match_players p WHERE p.match_id = m.id)
                     <= :fullBefore)
          ORDER BY m.created_at
          LIMIT :limit
          """,
      nativeQuery = true)
  List<UUID> findIdsToExpire(
      @Param("waitingCreatedBefore") Instant waitingCreatedBefore,
      @Param("fullBefore") Instant fullBefore,
      @Param("limit") int limit);

  @Query(
      value =
          """
          SELECT id FROM matches
          WHERE status = 'ACTIVE' AND started_at + duration_seconds * INTERVAL '1 second' <= :now
          ORDER BY started_at
          LIMIT :limit
          """,
      nativeQuery = true)
  List<UUID> findActiveIdsEndedBy(@Param("now") Instant now, @Param("limit") int limit);

  @Query(
      value = "SELECT id FROM matches WHERE status = 'FINISHING' ORDER BY updated_at LIMIT :limit",
      nativeQuery = true)
  List<UUID> findFinishingIds(@Param("limit") int limit);

  /** Usa a coluna {@code in_progress}, mantida por trigger e não mapeada (V7). */
  @Query(
      value = "SELECT EXISTS (SELECT 1 FROM match_players WHERE user_id = :userId AND in_progress)",
      nativeQuery = true)
  boolean existsInProgressByUserId(@Param("userId") UUID userId);
}
