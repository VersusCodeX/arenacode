package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.InviteToken;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchInvitation;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerSide;
import com.arenacode.arenacode.platform.exception.BusinessRuleViolationException;
import com.arenacode.arenacode.platform.exception.ConflictException;
import com.arenacode.arenacode.platform.exception.ResourceNotFoundException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de salas 1v1 (RF03.1, RF03.2, RF03.3): criar, consultar, entrar e gerar convite.
 *
 * <p>Sala privada só é visível a seus jogadores; para os demais, inclusive com convite inválido, a
 * resposta é "não encontrada", para não revelar que a sala existe.
 */
@Service
public class MatchRoomService {

  private static final String MATCH = "Match";

  private final MatchRepository matchRepository;
  private final MatchInvitationRepository invitationRepository;
  private final ProblemSelector problemSelector;
  private final MatchProperties properties;
  private final Clock clock;

  public MatchRoomService(
      MatchRepository matchRepository,
      MatchInvitationRepository invitationRepository,
      ProblemSelector problemSelector,
      MatchProperties properties,
      Clock clock) {
    this.matchRepository = matchRepository;
    this.invitationRepository = invitationRepository;
    this.problemSelector = problemSelector;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Cria a sala com o criador como primeiro jogador. O problema é sorteado agora e revelado aos
   * jogadores quando a partida inicia ({@code ACTIVE}), de modo que os dois recebem o mesmo
   * problema e nenhum o lê antes de o tempo começar.
   */
  @Transactional
  public CreatedRoom createRoom(UUID userId, MatchVisibility visibility) {
    Instant now = clock.instant();
    ensureNotInMatchInProgress(userId);
    UUID problemId =
        problemSelector
            .pickPlayableProblem()
            .orElseThrow(
                () ->
                    new BusinessRuleViolationException(
                        "No published problem is available for matches"));

    Match match = Match.create(problemId, visibility, properties.defaultDuration(), userId, now);
    match.addPlayer(userId, PlayerSide.PLAYER_ONE, null, now);
    Match saved = save(match);

    if (visibility != MatchVisibility.PRIVATE) {
      return new CreatedRoom(saved, null);
    }
    MatchInvitation.Issued issued =
        MatchInvitation.issue(saved.getId(), userId, now, MatchInvitation.DEFAULT_TTL);
    invitationRepository.save(issued.invitation());
    return new CreatedRoom(saved, issued);
  }

  @Transactional(readOnly = true)
  public Match getRoom(UUID matchId, UUID userId) {
    Match match = findMatch(matchId);
    if (match.getVisibility() == MatchVisibility.PRIVATE && !match.hasPlayer(userId)) {
      throw notFound(matchId);
    }
    return match;
  }

  /**
   * Entra na sala. Sala privada exige um convite válido dela. Repetir a entrada de quem já é
   * jogador devolve a sala sem alterar nada.
   */
  @Transactional
  public Match joinRoom(UUID matchId, UUID userId, String inviteToken) {
    Instant now = clock.instant();
    Match match = findMatch(matchId);
    if (match.hasPlayer(userId)) {
      return match;
    }

    Optional<MatchInvitation> invitation = Optional.empty();
    if (match.getVisibility() == MatchVisibility.PRIVATE) {
      invitation = Optional.of(findUsableInvitation(match, inviteToken, now));
    }
    if (!match.isJoinable()) {
      throw new ConflictException("Match is not accepting players");
    }
    ensureNotInMatchInProgress(userId);

    PlayerSide side =
        match
            .availableSide()
            .orElseThrow(() -> new ConflictException("Match is not accepting players"));
    match.addPlayer(userId, side, null, now);
    Match saved = save(match);
    invitation.ifPresent(
        usable -> {
          usable.accept(userId, now);
          invitationRepository.save(usable);
        });
    return saved;
  }

  /** Revoga o convite pendente e gera outro. Só jogadores de sala privada aguardando oponente. */
  @Transactional
  public MatchInvitation.Issued renewInvitation(UUID matchId, UUID userId) {
    Instant now = clock.instant();
    Match match = getRoom(matchId, userId);
    if (match.getVisibility() != MatchVisibility.PRIVATE) {
      throw new ConflictException("Only private matches use invitations");
    }
    if (match.getStatus() != MatchStatus.WAITING_FOR_PLAYERS) {
      throw new ConflictException("Match is no longer waiting for players");
    }
    invitationRepository
        .findPendingByMatchId(matchId)
        .ifPresent(
            pending -> {
              pending.revoke();
              invitationRepository.save(pending);
            });
    MatchInvitation.Issued issued =
        MatchInvitation.issue(matchId, userId, now, MatchInvitation.DEFAULT_TTL);
    invitationRepository.save(issued.invitation());
    return issued;
  }

  private MatchInvitation findUsableInvitation(Match match, String inviteToken, Instant now) {
    if (inviteToken == null || inviteToken.isBlank()) {
      throw notFound(match.getId());
    }
    return invitationRepository
        .findByTokenHash(InviteToken.hash(inviteToken))
        .filter(invitation -> invitation.getMatchId().equals(match.getId()))
        .filter(invitation -> invitation.isUsable(now))
        .orElseThrow(() -> notFound(match.getId()));
  }

  private void ensureNotInMatchInProgress(UUID userId) {
    if (matchRepository.isUserInMatchInProgress(userId)) {
      throw new ConflictException("User is already in a match in progress");
    }
  }

  private Match save(Match match) {
    try {
      return matchRepository.save(match);
    } catch (OptimisticLockingFailureException e) {
      throw new ConflictException("Match was changed concurrently; try again");
    } catch (DataIntegrityViolationException e) {
      // Concorrência com outra entrada do mesmo usuário: o banco garante a regra (V7).
      throw new ConflictException("User is already in a match in progress");
    }
  }

  private Match findMatch(UUID matchId) {
    return matchRepository.findById(matchId).orElseThrow(() -> notFound(matchId));
  }

  private static ResourceNotFoundException notFound(UUID matchId) {
    return new ResourceNotFoundException(MATCH, matchId.toString());
  }

  /** Sala criada e, quando privada, o convite gerado com o token bruto. */
  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP",
      justification =
          "Transporta o agregado recém-persistido do caso de uso ao adapter web, que só o lê para"
              + " montar a resposta; copiar o agregado não protegeria nenhuma invariante.")
  public record CreatedRoom(Match match, MatchInvitation.Issued invitation) {}
}
