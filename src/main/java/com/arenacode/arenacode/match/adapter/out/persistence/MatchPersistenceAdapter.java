package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.application.MatchEventsRecorded;
import com.arenacode.arenacode.match.application.MatchRepository;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchEvent;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Implementa {@link MatchRepository} com Spring Data JPA, convertendo entre domínio e JPA. */
@Repository
class MatchPersistenceAdapter implements MatchRepository {

  private final MatchJpaRepository jpaRepository;
  private final MatchEventJpaRepository eventRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final JsonMapper jsonMapper;

  MatchPersistenceAdapter(
      MatchJpaRepository jpaRepository,
      MatchEventJpaRepository eventRepository,
      ApplicationEventPublisher eventPublisher,
      JsonMapper jsonMapper) {
    this.jpaRepository = jpaRepository;
    this.eventRepository = eventRepository;
    this.eventPublisher = eventPublisher;
    this.jsonMapper = jsonMapper;
  }

  /**
   * Grava a partida e, na mesma transação, os eventos registrados por ela. Os eventos seguem para
   * entrega como {@link MatchEventsRecorded}, que só é processado depois do commit.
   */
  @Override
  @Transactional
  public Match save(Match match) {
    // saveAndFlush: a versão devolvida já reflete o UPDATE, e violações de constraint (como o
    // jogador já estar em outra partida em andamento) aparecem aqui, não num flush posterior.
    Match saved = toDomain(jpaRepository.saveAndFlush(toEntity(match)));
    List<MatchEvent> events = match.pullPendingEvents();
    if (!events.isEmpty()) {
      eventRepository.saveAllAndFlush(events.stream().map(this::toEntity).toList());
      eventPublisher.publishEvent(new MatchEventsRecorded(match.getId(), events));
    }
    return saved;
  }

  private MatchEventJpaEntity toEntity(MatchEvent event) {
    return new MatchEventJpaEntity(
        event.matchId(),
        event.sequence(),
        event.type(),
        event.actorUserId(),
        jsonMapper.writeValueAsString(event.payload()),
        event.occurredAt());
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Match> findById(UUID id) {
    return jpaRepository.findWithPlayersById(id).map(MatchPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<Match> findByIdForUpdate(UUID id) {
    // A trava vem de uma consulta só da partida; os jogadores carregam em seguida, na mesma
    // transação. O PostgreSQL não aceita FOR UPDATE no lado opcional de um LEFT JOIN.
    return jpaRepository.findByIdForUpdate(id).map(MatchPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<Match> findByIdForShare(UUID id) {
    return jpaRepository.findByIdForShare(id).map(MatchPersistenceAdapter::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findActiveIds(int limit) {
    return jpaRepository.findActiveIds(limit);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findIdsToExpire(Instant waitingCreatedBefore, Instant fullBefore, int limit) {
    return jpaRepository.findIdsToExpire(waitingCreatedBefore, fullBefore, limit);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findActiveIdsEndedBy(Instant now, int limit) {
    return jpaRepository.findActiveIdsEndedBy(now, limit);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> findFinishingIds(int limit) {
    return jpaRepository.findFinishingIds(limit);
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
            match.getVersion(),
            match.getLastEventSequence());
    for (MatchPlayer player : match.getPlayers()) {
      entity.addPlayer(
          new MatchPlayerJpaEntity(
              entity,
              player.getUserId(),
              player.getSide(),
              player.getRatingBefore(),
              player.getRatingAfter(),
              player.getResult(),
              player.getJoinedAt(),
              player.getReadyAt()));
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
        entity.getLastEventSequence(),
        entity.getPlayers().stream()
            .map(
                player ->
                    MatchPlayer.restore(
                        player.getId().getUserId(),
                        player.getSide(),
                        player.getRatingBefore(),
                        player.getRatingAfter(),
                        player.getResult(),
                        player.getJoinedAt(),
                        player.getReadyAt()))
            .toList());
  }
}
