package com.arenacode.arenacode.match.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Raiz do agregado de partida 1v1 (RF03). Controla jogadores, transições de estado e resultado.
 *
 * <p>Regras garantidas aqui:
 *
 * <ul>
 *   <li>no máximo dois jogadores, com usuários e lados distintos;
 *   <li>a partida fica {@code READY} quando o segundo jogador entra e só inicia com dois jogadores;
 *   <li>transições seguem {@link MatchStatus#canTransitionTo(MatchStatus)}.
 * </ul>
 *
 * <p>A regra de um jogador por partida em andamento depende de outras partidas e é garantida no
 * banco (migration V7).
 */
public final class Match {

  public static final int MAX_PLAYERS = 2;
  public static final Duration DEFAULT_DURATION = Duration.ofMinutes(30);
  public static final Duration MIN_DURATION = Duration.ofMinutes(1);
  public static final Duration MAX_DURATION = Duration.ofHours(3);

  private final UUID id;
  private final UUID problemId;
  private final MatchVisibility visibility;
  private final Duration duration;
  private final UUID createdBy;
  private final Instant createdAt;
  private final Long version;
  private final List<MatchPlayer> players;
  private MatchStatus status;
  private Instant startedAt;
  private Instant finishedAt;

  private Match(
      UUID id,
      UUID problemId,
      MatchVisibility visibility,
      MatchStatus status,
      Duration duration,
      UUID createdBy,
      Instant createdAt,
      Instant startedAt,
      Instant finishedAt,
      Long version,
      List<MatchPlayer> players) {
    this.id = Objects.requireNonNull(id, "id must not be null");
    this.problemId = Objects.requireNonNull(problemId, "problemId must not be null");
    this.visibility = Objects.requireNonNull(visibility, "visibility must not be null");
    this.status = Objects.requireNonNull(status, "status must not be null");
    this.duration = validateDuration(duration);
    this.createdBy = createdBy;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    this.startedAt = startedAt;
    this.finishedAt = finishedAt;
    this.version = version;
    this.players = new ArrayList<>(Objects.requireNonNull(players, "players must not be null"));
  }

  /** Cria uma sala nova, aguardando jogadores. */
  public static Match create(
      UUID problemId, MatchVisibility visibility, Duration duration, UUID createdBy, Instant now) {
    return new Match(
        UUID.randomUUID(),
        problemId,
        visibility,
        MatchStatus.WAITING_FOR_PLAYERS,
        duration,
        createdBy,
        now,
        null,
        null,
        null,
        List.of());
  }

  /** Reconstitui uma partida já persistida. Uso restrito a adapters de persistência. */
  public static Match restore(
      UUID id,
      UUID problemId,
      MatchVisibility visibility,
      MatchStatus status,
      Duration duration,
      UUID createdBy,
      Instant createdAt,
      Instant startedAt,
      Instant finishedAt,
      Long version,
      List<MatchPlayer> players) {
    if (players.size() > MAX_PLAYERS) {
      throw new IllegalArgumentException("A match has at most " + MAX_PLAYERS + " players");
    }
    return new Match(
        id,
        problemId,
        visibility,
        status,
        duration,
        createdBy,
        createdAt,
        startedAt,
        finishedAt,
        version,
        players);
  }

  /**
   * Adiciona um jogador à sala. Quando o segundo jogador entra, a partida passa a {@code READY}.
   *
   * @param ratingBefore rating do jogador ao entrar; {@code null} quando ainda não se aplica
   */
  public MatchPlayer addPlayer(UUID userId, PlayerSide side, Integer ratingBefore, Instant now) {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(side, "side must not be null");
    if (!isJoinable()) {
      throw new IllegalStateException("Match is not accepting players in status " + status);
    }
    if (hasPlayer(userId)) {
      throw new IllegalStateException("User already joined this match");
    }
    if (findPlayerBySide(side).isPresent()) {
      throw new IllegalStateException("Side " + side + " is already taken");
    }
    MatchPlayer player = new MatchPlayer(userId, side, ratingBefore, now);
    players.add(player);
    if (players.size() == MAX_PLAYERS) {
      transitionTo(MatchStatus.READY);
    }
    return player;
  }

  /** Inicia a partida: {@code READY} → {@code ACTIVE}. */
  public void start(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    ensureTransition(MatchStatus.ACTIVE);
    if (players.size() != MAX_PLAYERS || players.get(0).getSide() == players.get(1).getSide()) {
      throw new IllegalStateException("An active match needs two players on distinct sides");
    }
    transitionTo(MatchStatus.ACTIVE);
    startedAt = now;
  }

  /**
   * Para de aceitar submissões e aguarda as avaliações pendentes: {@code ACTIVE} → {@code
   * FINISHING}.
   */
  public void beginFinishing() {
    transitionTo(MatchStatus.FINISHING);
  }

  /** Encerra com vencedor: {@code FINISHING} → {@code FINISHED}. */
  public void finishWithWinner(UUID winnerUserId, Instant now) {
    Objects.requireNonNull(winnerUserId, "winnerUserId must not be null");
    if (!hasPlayer(winnerUserId)) {
      throw new IllegalArgumentException("Winner must be a player of this match");
    }
    finish(now);
    for (MatchPlayer player : players) {
      player.assignResult(
          player.getUserId().equals(winnerUserId) ? MatchPlayerResult.WIN : MatchPlayerResult.LOSS);
    }
  }

  /** Encerra empatada: {@code FINISHING} → {@code FINISHED}. */
  public void finishAsDraw(Instant now) {
    finish(now);
    players.forEach(player -> player.assignResult(MatchPlayerResult.DRAW));
  }

  /** Cancela a partida; permitido antes do início ou durante a partida. */
  public void cancel(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    transitionTo(MatchStatus.CANCELLED);
    finishedAt = now;
  }

  /** Expira a sala que não chegou a iniciar. */
  public void expire(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    transitionTo(MatchStatus.EXPIRED);
    finishedAt = now;
  }

  public boolean isJoinable() {
    return status == MatchStatus.WAITING_FOR_PLAYERS && players.size() < MAX_PLAYERS;
  }

  public boolean isActive() {
    return status == MatchStatus.ACTIVE;
  }

  public boolean hasPlayer(UUID userId) {
    return players.stream().anyMatch(player -> player.getUserId().equals(userId));
  }

  public Optional<MatchPlayer> findPlayer(UUID userId) {
    return players.stream().filter(player -> player.getUserId().equals(userId)).findFirst();
  }

  /** Primeiro lado ainda livre, na ordem de {@link PlayerSide}; vazio quando a sala está cheia. */
  public Optional<PlayerSide> availableSide() {
    for (PlayerSide side : PlayerSide.values()) {
      if (findPlayerBySide(side).isEmpty()) {
        return Optional.of(side);
      }
    }
    return Optional.empty();
  }

  /** Momento em que o tempo da partida acaba; vazio enquanto a partida não iniciou. */
  public Optional<Instant> endsAt() {
    return Optional.ofNullable(startedAt).map(start -> start.plus(duration));
  }

  private void finish(Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    transitionTo(MatchStatus.FINISHED);
    finishedAt = now;
  }

  private Optional<MatchPlayer> findPlayerBySide(PlayerSide side) {
    return players.stream().filter(player -> player.getSide() == side).findFirst();
  }

  private void ensureTransition(MatchStatus target) {
    if (!status.canTransitionTo(target)) {
      throw new InvalidMatchStateTransitionException(status, target);
    }
  }

  private void transitionTo(MatchStatus target) {
    ensureTransition(target);
    status = target;
  }

  private static Duration validateDuration(Duration duration) {
    Objects.requireNonNull(duration, "duration must not be null");
    if (duration.compareTo(MIN_DURATION) < 0 || duration.compareTo(MAX_DURATION) > 0) {
      throw new IllegalArgumentException(
          "duration must be between " + MIN_DURATION + " and " + MAX_DURATION);
    }
    if (duration.getNano() != 0) {
      throw new IllegalArgumentException("duration must be a whole number of seconds");
    }
    return duration;
  }

  public UUID getId() {
    return id;
  }

  public UUID getProblemId() {
    return problemId;
  }

  public MatchVisibility getVisibility() {
    return visibility;
  }

  public MatchStatus getStatus() {
    return status;
  }

  public Duration getDuration() {
    return duration;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getFinishedAt() {
    return finishedAt;
  }

  /** Versão para locking otimista; {@code null} enquanto a partida não foi persistida. */
  public Long getVersion() {
    return version;
  }

  public List<MatchPlayer> getPlayers() {
    return List.copyOf(players);
  }
}
