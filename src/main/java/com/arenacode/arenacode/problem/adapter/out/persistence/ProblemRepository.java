package com.arenacode.arenacode.problem.adapter.out.persistence;

import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.ProblemStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface ProblemRepository extends JpaRepository<Problem, UUID> {

  Optional<Problem> findBySlug(String slug);

  boolean existsBySlug(String slug);

  @EntityGraph(attributePaths = "testCases")
  Optional<Problem> findWithTestCasesById(UUID id);

  Page<Problem> findByStatus(ProblemStatus status, Pageable pageable);

  Page<Problem> findByStatusAndDifficulty(
      ProblemStatus status, Difficulty difficulty, Pageable pageable);

  /** Mesmo critério de {@code Problem.canBeUsedInMatch()}, aplicado no banco. */
  @Query(
      value =
          "SELECT p.id FROM problems p WHERE p.status = 'PUBLISHED' AND EXISTS (SELECT 1 FROM"
              + " test_cases t WHERE t.problem_id = p.id AND t.enabled AND t.visibility ="
              + " 'PRIVATE') ORDER BY random() LIMIT 1",
      nativeQuery = true)
  Optional<UUID> findRandomPlayableProblemId();
}
