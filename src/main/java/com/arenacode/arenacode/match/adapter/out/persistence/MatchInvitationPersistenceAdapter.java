package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.application.MatchInvitationRepository;
import com.arenacode.arenacode.match.domain.InvitationStatus;
import com.arenacode.arenacode.match.domain.MatchInvitation;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Implementa {@link MatchInvitationRepository} com Spring Data JPA. */
@Repository
class MatchInvitationPersistenceAdapter implements MatchInvitationRepository {

  private final MatchInvitationJpaRepository jpaRepository;

  MatchInvitationPersistenceAdapter(MatchInvitationJpaRepository jpaRepository) {
    this.jpaRepository = jpaRepository;
  }

  @Override
  @Transactional
  public MatchInvitation save(MatchInvitation invitation) {
    // saveAndFlush: ao trocar o convite, a revogação do anterior precisa chegar ao banco antes da
    // inserção do novo, por causa do índice único de convite pendente por partida.
    return toDomain(jpaRepository.saveAndFlush(toEntity(invitation)));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<MatchInvitation> findByTokenHash(String tokenHash) {
    return jpaRepository
        .findByTokenHash(tokenHash)
        .map(MatchInvitationPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<MatchInvitation> findPendingByMatchId(UUID matchId) {
    return jpaRepository
        .findByMatchIdAndStatus(matchId, InvitationStatus.PENDING)
        .map(MatchInvitationPersistenceAdapter::toDomain);
  }

  private static MatchInvitationJpaEntity toEntity(MatchInvitation invitation) {
    return new MatchInvitationJpaEntity(
        invitation.getId(),
        invitation.getMatchId(),
        invitation.getTokenHash(),
        invitation.getStatus(),
        invitation.getInvitedBy(),
        invitation.getAcceptedBy(),
        invitation.getCreatedAt(),
        invitation.getExpiresAt(),
        invitation.getAcceptedAt());
  }

  private static MatchInvitation toDomain(MatchInvitationJpaEntity entity) {
    return MatchInvitation.restore(
        entity.getId(),
        entity.getMatchId(),
        entity.getTokenHash(),
        entity.getStatus(),
        entity.getInvitedBy(),
        entity.getAcceptedBy(),
        entity.getCreatedAt(),
        entity.getExpiresAt(),
        entity.getAcceptedAt());
  }
}
