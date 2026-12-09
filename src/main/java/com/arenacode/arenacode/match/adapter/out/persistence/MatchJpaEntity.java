package com.arenacode.arenacode.match.adapter.out.persistence;

import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Mapeamento JPA de {@code matches}. O domínio fica em {@code match.domain.Match}. */
@Entity
@Table(name = "matches")
class MatchJpaEntity {

  @Id private UUID id;

  @Column(name = "problem_id", nullable = false)
  private UUID problemId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MatchVisibility visibility;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private MatchStatus status;

  @Column(name = "duration_seconds", nullable = false)
  private int durationSeconds;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "finished_at")
  private Instant finishedAt;

  @Version
  @Column(nullable = false)
  private Long version;

  @Column(name = "last_event_sequence", nullable = false)
  private long lastEventSequence;

  @OneToMany(mappedBy = "match", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("side ASC")
  private List<MatchPlayerJpaEntity> players = new ArrayList<>();

  protected MatchJpaEntity() {}

  MatchJpaEntity(
      UUID id,
      UUID problemId,
      MatchVisibility visibility,
      MatchStatus status,
      int durationSeconds,
      UUID createdBy,
      Instant createdAt,
      Instant startedAt,
      Instant finishedAt,
      Long version,
      long lastEventSequence) {
    this.id = id;
    this.problemId = problemId;
    this.visibility = visibility;
    this.status = status;
    this.durationSeconds = durationSeconds;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.lastEventSequence = lastEventSequence;
    this.startedAt = startedAt;
    this.finishedAt = finishedAt;
    this.version = version;
  }

  void addPlayer(MatchPlayerJpaEntity player) {
    players.add(player);
  }

  UUID getId() {
    return id;
  }

  UUID getProblemId() {
    return problemId;
  }

  MatchVisibility getVisibility() {
    return visibility;
  }

  MatchStatus getStatus() {
    return status;
  }

  int getDurationSeconds() {
    return durationSeconds;
  }

  UUID getCreatedBy() {
    return createdBy;
  }

  Instant getCreatedAt() {
    return createdAt;
  }

  Instant getStartedAt() {
    return startedAt;
  }

  Instant getFinishedAt() {
    return finishedAt;
  }

  Long getVersion() {
    return version;
  }

  List<MatchPlayerJpaEntity> getPlayers() {
    return List.copyOf(players);
  }

  long getLastEventSequence() {
    return lastEventSequence;
  }
}
