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
 *   <li>a partida fica {@code READY} quando o segundo jogador entra e inicia quando os dois
 *       confirmam que estão prontos;
 *   <li>transições seguem {@link MatchStatus#canTransitionTo(MatchStatus)};
 *   <li>cada mudança que interessa aos clientes registra um {@link MatchEvent} com a próxima
 *       sequência da partida (RF08).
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
  private long lastEventSequence;
  private final List<MatchEvent> pendingEvents = new ArrayList<>();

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
      long lastEventSequence,
      List<MatchPlayer> players) {
    if (lastEventSequence < 0) {
      throw new IllegalArgumentException("lastEventSequence must not be negative");
    }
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
    this.lastEventSequence = lastEventSequence;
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
        0,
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
      long lastEventSequence,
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
        lastEventSequence,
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
    record(new MatchEventPayload.PlayerJoined(userId, side), userId, now);
    return player;
  }

  /**
   * Registra que o jogador está pronto. Quando os dois confirmam, a partida inicia ({@code READY} →
   * {@code ACTIVE}). Repetir a confirmação não altera nada.
   */
  public void confirmReady(UUID userId, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    MatchPlayer player =
        findPlayer(userId)
            .orElseThrow(() -> new IllegalArgumentException("User is not a player of this match"));
    if (status != MatchStatus.READY) {
      throw new IllegalStateException("Match is not waiting for players to be ready: " + status);
    }
    if (!player.isReady()) {
      player.markReady(now);
      record(new MatchEventPayload.PlayerReady(userId), userId, now);
    }
    if (players.stream().allMatch(MatchPlayer::isReady)) {
      start(now);
    }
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
    record(new MatchEventPayload.MatchStarted(problemId, now, now.plus(duration)), null, now);
  }

  /**
   * Para de aceitar submissões e aguarda as avaliações pendentes: {@code ACTIVE} → {@code
   * FINISHING}.
   */
  public void beginFinishing() {
    transitionTo(MatchStatus.FINISHING);
  }

  /**
   * Encerra com o resultado decidido pela regra de vitória: {@code FINISHING} → {@code FINISHED}.
   */
  public void finishWith(MatchOutcome outcome, Instant now) {
    Objects.requireNonNull(outcome, "outcome must not be null");
    outcome
        .winnerUserId()
        .ifPresentOrElse(winner -> finishWithWinner(winner, now), () -> finishAsDraw(now));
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
    recordFinished(now);
  }

  /** Encerra empatada: {@code FINISHING} → {@code FINISHED}. */
  public void finishAsDraw(Instant now) {
    finish(now);
    players.forEach(player -> player.assignResult(MatchPlayerResult.DRAW));
    recordFinished(now);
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
    MatchEventPayload.MatchExpired.Reason reason =
        status == MatchStatus.WAITING_FOR_PLAYERS
            ? MatchEventPayload.MatchExpired.Reason.NO_OPPONENT
            : MatchEventPayload.MatchExpired.Reason.NOT_READY;
    transitionTo(MatchStatus.EXPIRED);
    finishedAt = now;
    record(new MatchEventPayload.MatchExpired(reason), null, now);
  }

  /**
   * Registra que um jogador enviou código, para o placar mostrar que ele aguarda avaliação (issue
   * #41). Só com a partida {@code ACTIVE}, a única em que se aceita submissão. Não muda o estado da
   * partida.
   */
  public void recordSubmissionReceived(UUID userId, Instant now) {
    if (!hasPlayer(userId)) {
      throw new IllegalArgumentException("User is not a player of this match");
    }
    if (!isActive()) {
      throw new IllegalStateException("Match is not accepting submissions: " + status);
    }
    record(new MatchEventPayload.SubmissionReceived(userId), userId, now);
  }

  /**
   * Registra o resultado agregado de uma submissão de um jogador (issue #40). Não muda o estado da
   * partida.
   *
   * @param submittedAt horário em que o servidor recebeu a submissão
   */
  public void recordSubmissionEvaluated(
      UUID userId,
      String verdict,
      int testsPassed,
      int testsTotal,
      Instant submittedAt,
      Instant now) {
    if (!hasPlayer(userId)) {
      throw new IllegalArgumentException("User is not a player of this match");
    }
    record(
        new MatchEventPayload.SubmissionEvaluated(
            userId, verdict, testsPassed, testsTotal, submittedAt),
        userId,
        now);
  }

  /**
   * Devolve os eventos registrados desde a última gravação e os esquece; quem chama é o adapter de
   * persistência, que os grava na mesma transação da partida.
   */
  public List<MatchEvent> pullPendingEvents() {
    List<MatchEvent> events = List.copyOf(pendingEvents);
    pendingEvents.clear();
    return events;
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

  /** Momento em que a sala ficou completa: a entrada do segundo jogador; vazio antes disso. */
  public Optional<Instant> fullSince() {
    if (players.size() < MAX_PLAYERS) {
      return Optional.empty();
    }
    return players.stream().map(MatchPlayer::getJoinedAt).max(Instant::compareTo);
  }

  /** Indica se a partida está {@code ACTIVE} e o seu tempo já acabou. */
  public boolean isTimeUp(Instant now) {
    return status == MatchStatus.ACTIVE && endsAt().filter(end -> !now.isBefore(end)).isPresent();
  }

  /**
   * Indica se a sala deve expirar por não ter iniciado a tempo: aguardando oponente há {@code
   * waitingTimeout} ou completa há {@code readyTimeout} sem que os dois confirmem.
   */
  public boolean isStale(Instant now, Duration waitingTimeout, Duration readyTimeout) {
    return switch (status) {
      case WAITING_FOR_PLAYERS -> !now.isBefore(createdAt.plus(waitingTimeout));
      case READY ->
          fullSince().filter(since -> !now.isBefore(since.plus(readyTimeout))).isPresent();
      default -> false;
    };
  }

  private void record(MatchEventPayload payload, UUID actorUserId, Instant now) {
    Objects.requireNonNull(now, "now must not be null");
    lastEventSequence++;
    pendingEvents.add(new MatchEvent(id, lastEventSequence, actorUserId, now, payload));
  }

  private void recordFinished(Instant now) {
    record(
        new MatchEventPayload.MatchFinished(
            players.stream()
                .map(
                    player ->
                        new MatchEventPayload.MatchFinished.PlayerOutcome(
                            player.getUserId(), player.getResult()))
                .toList()),
        null,
        now);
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

  /** Sequência do último evento registrado; {@code 0} quando ainda não houve evento. */
  public long getLastEventSequence() {
    return lastEventSequence;
  }

  public List<MatchPlayer> getPlayers() {
    return List.copyOf(players);
  }
}
