package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.application.MatchRepository;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Implementa {@link MatchRepository} com Spring Data JPA, convertendo entre domínio e JPA. */
@Repository
class MatchPersistenceAdapter implements MatchRepository {

  private final MatchJpaRepository jpaRepository;

  MatchPersistenceAdapter(MatchJpaRepository jpaRepository) {
    this.jpaRepository = jpaRepository;
  }

  @Override
  @Transactional
  public Match save(Match match) {
    // saveAndFlush: a versão devolvida já reflete o UPDATE, e violações de constraint (como o
    // jogador já estar em outra partida em andamento) aparecem aqui, não num flush posterior.
    return toDomain(jpaRepository.saveAndFlush(toEntity(match)));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Match> findById(UUID id) {
    return jpaRepository.findWithPlayersById(id).map(MatchPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isUserInMatchInProgress(UUID userId) {
    return jpaRepository.existsInProgressByUserId(userId);
  }

  static MatchJpaEntity toEntity(Match match) {
    MatchJpaEntity entity =
        new MatchJpaEntity(
            match.getId(),
            match.getProblemId(),
            match.getVisibility(),
            match.getStatus(),
            Math.toIntExact(match.getDuration().toSeconds()),
            match.getCreatedBy(),
            match.getCreatedAt(),
            match.getStartedAt(),
            match.getFinishedAt(),
            match.getVersion());
    for (MatchPlayer player : match.getPlayers()) {
      entity.addPlayer(
          new MatchPlayerJpaEntity(
              entity,
              player.getUserId(),
              player.getSide(),
              player.getRatingBefore(),
              player.getRatingAfter(),
              player.getResult(),
              player.getJoinedAt()));
    }
    return entity;
  }

  static Match toDomain(MatchJpaEntity entity) {
    return Match.restore(
        entity.getId(),
        entity.getProblemId(),
        entity.getVisibility(),
        entity.getStatus(),
        Duration.ofSeconds(entity.getDurationSeconds()),
        entity.getCreatedBy(),
        entity.getCreatedAt(),
        entity.getStartedAt(),
        entity.getFinishedAt(),
        entity.getVersion(),
        entity.getPlayers().stream()
            .map(
                player ->
                    MatchPlayer.restore(
                        player.getId().getUserId(),
                        player.getSide(),
                        player.getRatingBefore(),
                        player.getRatingAfter(),
                        player.getResult(),
                        player.getJoinedAt()))
            .toList());
  }
}
