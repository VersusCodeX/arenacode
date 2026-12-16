package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchOutcome;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerStanding;
import com.arenacode.arenacode.platform.exception.ConflictException;
import com.arenacode.arenacode.platform.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ciclo de vida da partida (RF03, issue #36): início com o "pronto" dos dois jogadores, fim do
 * tempo, vencedor e expiração de salas que não iniciaram. O servidor é a fonte de verdade.
 *
 * <p>Toda decisão trava a linha da partida ({@link MatchRepository#findByIdForUpdate}), de modo que
 * o fim do tempo, a primeira solução aceita e o encerramento não se cruzam (ADR 0006). Cada método
 * roda na sua transação: o resultado e o status final são gravados juntos.
 */
@Service
public class MatchLifecycleService {

  private static final String MATCH = "Match";

  private final MatchRepository matchRepository;
  private final MatchInvitationRepository invitationRepository;
  private final MatchStandingsQuery standingsQuery;
  private final MatchProperties properties;
  private final Clock clock;

  public MatchLifecycleService(
      MatchRepository matchRepository,
      MatchInvitationRepository invitationRepository,
      MatchStandingsQuery standingsQuery,
      MatchProperties properties,
      Clock clock) {
    this.matchRepository = matchRepository;
    this.invitationRepository = invitationRepository;
    this.standingsQuery = standingsQuery;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Confirma que o jogador está pronto; quando os dois confirmam, a partida inicia. Repetir a
   * confirmação com a partida {@code READY} ou {@code ACTIVE} devolve a partida sem alterar nada.
   */
  @Transactional
  public Match confirmReady(UUID matchId, UUID userId) {
    Instant now = clock.instant();
    Match match = matchRepository.findByIdForUpdate(matchId).orElseThrow(() -> notFound(matchId));
    Optional<MatchPlayer> player = match.findPlayer(userId);
    if (player.isEmpty()) {
      if (match.getVisibility() == MatchVisibility.PRIVATE) {
        throw notFound(matchId);
      }
      throw new ConflictException("Only players of this match can confirm they are ready");
    }

    MatchStatus status = match.getStatus();
    if (player.get().isReady() && (status == MatchStatus.READY || status == MatchStatus.ACTIVE)) {
      return match;
    }
    if (status == MatchStatus.WAITING_FOR_PLAYERS) {
      throw new ConflictException("Match is still waiting for an opponent");
    }
    if (status != MatchStatus.READY) {
      throw new ConflictException("Match is no longer waiting for players to be ready");
    }
    match.confirmReady(userId, now);
    return matchRepository.save(match);
  }

  /**
   * Registra o evento {@code SUBMISSION_RECEIVED} (#41) na transação que grava a submissão, que é
   * obrigatória e já travou a partida ({@link MatchParticipationQuery#lockForSubmission}). Assim o
   * evento só existe se a submissão existir. Fora de {@code ACTIVE} não altera nada.
   *
   * @param submittedAt horário em que o servidor recebeu a submissão
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void onSubmissionReceived(UUID matchId, UUID userId, Instant submittedAt) {
    matchRepository
        .findByIdForUpdate(matchId)
        .filter(Match::isActive)
        .ifPresent(
            match -> {
              match.recordSubmissionReceived(userId, submittedAt);
              matchRepository.save(match);
            });
  }

  /**
   * Aviso do worker de que uma submissão da partida foi avaliada (#40): registra o evento {@code
   * SUBMISSION_EVALUATED} enquanto a partida está {@code ACTIVE} ou {@code FINISHING} e, na
   * primeira solução aceita, a partida para de aceitar submissões ({@code ACTIVE} → {@code
   * FINISHING}). Em outro estado, ou se a partida não existe, não altera nada.
   *
   * @param verdict status terminal da submissão, como texto
   * @param submittedAt horário em que o servidor recebeu a submissão
   * @param accepted a submissão resolveu o problema
   */
  @Transactional
  public void onSubmissionEvaluated(
      UUID matchId,
      UUID userId,
      String verdict,
      int testsPassed,
      int testsTotal,
      Instant submittedAt,
      boolean accepted) {
    Instant now = clock.instant();
    matchRepository
        .findByIdForUpdate(matchId)
        .filter(
            match ->
                match.getStatus() == MatchStatus.ACTIVE
                    || match.getStatus() == MatchStatus.FINISHING)
        .ifPresent(
            match -> {
              match.recordSubmissionEvaluated(
                  userId, verdict, testsPassed, testsTotal, submittedAt, now);
              if (accepted && match.isActive()) {
                match.beginFinishing();
              }
              matchRepository.save(match);
            });
  }

  /**
   * Reconciliação (ADR 0006): partida ativa que já tem submissão {@code ACCEPTED} para de aceitar
   * submissões ({@code ACTIVE} → {@code FINISHING}). Cobre avisos de resultado perdidos.
   */
  @Transactional
  public boolean stopIfSolved(UUID matchId) {
    Optional<Match> match =
        matchRepository
            .findByIdForUpdate(matchId)
            .filter(Match::isActive)
            .filter(active -> standingsQuery.hasAcceptedSubmission(matchId));
    match.ifPresent(
        solved -> {
          solved.beginFinishing();
          matchRepository.save(solved);
        });
    return match.isPresent();
  }

  /** Encerra o tempo da partida ativa que passou do limite ({@code ACTIVE} → {@code FINISHING}). */
  @Transactional
  public boolean closeIfTimeUp(UUID matchId) {
    Instant now = clock.instant();
    Optional<Match> match =
        matchRepository.findByIdForUpdate(matchId).filter(found -> found.isTimeUp(now));
    match.ifPresent(
        timedOut -> {
          timedOut.beginFinishing();
          matchRepository.save(timedOut);
        });
    return match.isPresent();
  }

  /**
   * Decide o resultado da partida em {@code FINISHING} quando nenhuma submissão está pendente e a
   * encerra ({@code FINISHED}). Enquanto houver submissão pendente, não altera nada.
   */
  @Transactional
  public boolean finishIfSettled(UUID matchId) {
    Instant now = clock.instant();
    Optional<Match> match =
        matchRepository
            .findByIdForUpdate(matchId)
            .filter(found -> found.getStatus() == MatchStatus.FINISHING);
    if (match.isEmpty() || standingsQuery.hasPendingSubmissions(matchId)) {
      return false;
    }
    Match finishing = match.get();
    finishing.finishWith(decideOutcome(finishing), now);
    matchRepository.save(finishing);
    return true;
  }

  /** Expira a sala que não iniciou no prazo e revoga o convite pendente. */
  @Transactional
  public boolean expireIfStale(UUID matchId) {
    Instant now = clock.instant();
    Optional<Match> match =
        matchRepository
            .findByIdForUpdate(matchId)
            .filter(
                found ->
                    found.isStale(now, properties.waitingTimeout(), properties.readyTimeout()));
    match.ifPresent(
        stale -> {
          stale.expire(now);
          matchRepository.save(stale);
          invitationRepository
              .findPendingByMatchId(matchId)
              .ifPresent(
                  pending -> {
                    pending.revoke();
                    invitationRepository.save(pending);
                  });
        });
    return match.isPresent();
  }

  private MatchOutcome decideOutcome(Match match) {
    Instant cutoff =
        match
            .endsAt()
            .orElseThrow(() -> new IllegalStateException("A finishing match must have started"));
    Map<UUID, PlayerStanding> byUser =
        standingsQuery.standings(match.getId(), cutoff).stream()
            .collect(Collectors.toMap(PlayerStanding::userId, Function.identity()));
    List<PlayerStanding> standings =
        match.getPlayers().stream()
            .map(MatchPlayer::getUserId)
            .map(userId -> byUser.getOrDefault(userId, PlayerStanding.none(userId)))
            .toList();
    return MatchOutcome.decide(standings.get(0), standings.get(1));
  }

  private static ResourceNotFoundException notFound(UUID matchId) {
    return new ResourceNotFoundException(MATCH, matchId.toString());
  }
}
