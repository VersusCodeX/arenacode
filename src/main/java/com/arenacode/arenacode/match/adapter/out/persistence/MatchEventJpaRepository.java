package com.arenacode.arenacode.match.adapter.out.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface MatchEventJpaRepository extends JpaRepository<MatchEventJpaEntity, UUID> {}
