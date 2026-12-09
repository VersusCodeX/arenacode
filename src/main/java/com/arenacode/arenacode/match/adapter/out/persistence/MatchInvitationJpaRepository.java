package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.domain.InvitationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface MatchInvitationJpaRepository extends JpaRepository<MatchInvitationJpaEntity, UUID> {

  Optional<MatchInvitationJpaEntity> findByTokenHash(String tokenHash);

  Optional<MatchInvitationJpaEntity> findByMatchIdAndStatus(UUID matchId, InvitationStatus status);
}
