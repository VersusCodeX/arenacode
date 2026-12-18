package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.application.MatchLifecycleService;
import com.arenacode.arenacode.match.application.MatchProblemService;
import com.arenacode.arenacode.match.application.MatchResultService;
import com.arenacode.arenacode.match.application.MatchRoomService;
import com.arenacode.arenacode.match.application.MatchSnapshotService;
import com.arenacode.arenacode.match.application.PlayerNames;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Salas 1v1: criar, consultar, entrar, renovar convite e confirmar "pronto". Aceita usuários e
 * convidados. Toda resposta de partida traz {@code serverTime}, para o cliente calcular o tempo
 * restante a partir de {@code endsAt} sem depender do próprio relógio.
 */
@RestController
@RequestMapping("/api/v1/matches")
public class MatchController {

  private final MatchRoomService matchRoomService;
  private final MatchLifecycleService lifecycleService;
  private final MatchSnapshotService snapshotService;
  private final MatchResultService resultService;
  private final MatchProblemService problemService;
  private final PlayerNames playerNames;
  private final Clock clock;

  public MatchController(
      MatchRoomService matchRoomService,
      MatchLifecycleService lifecycleService,
      MatchSnapshotService snapshotService,
      MatchResultService resultService,
      MatchProblemService problemService,
      PlayerNames playerNames,
      Clock clock) {
    this.matchRoomService = matchRoomService;
    this.lifecycleService = lifecycleService;
    this.snapshotService = snapshotService;
    this.resultService = resultService;
    this.problemService = problemService;
    this.playerNames = playerNames;
    this.clock = clock;
  }

  @PostMapping
  public ResponseEntity<CreateMatchResponse> create(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateMatchRequest request) {
    MatchRoomService.CreatedRoom room =
        matchRoomService.createRoom(
            userId(jwt), MatchVisibility.valueOf(request.visibility().name()));
    CreateMatchResponse body =
        new CreateMatchResponse(
            response(room.match()),
            room.invitation() == null ? null : InvitationResponse.from(room.invitation()));
    return ResponseEntity.created(URI.create("/api/v1/matches/" + room.match().getId())).body(body);
  }

  /** Estado da sala; também é o snapshot para reconexão ao WebSocket (RF08). */
  @GetMapping("/{matchId}")
  public MatchResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    MatchSnapshotService.MatchSnapshot snapshot = snapshotService.snapshot(matchId, userId(jwt));
    return MatchResponse.from(
        snapshot.match(), clock.instant(), snapshot.progress(), names(snapshot.match()));
  }

  /** Resultado final da partida encerrada ({@code FINISHED}); antes disso, {@code 409}. */
  @GetMapping("/{matchId}/result")
  public MatchResultResponse result(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    MatchResultService.MatchResult result = resultService.result(matchId, userId(jwt));
    return MatchResultResponse.from(result, names(result.match()));
  }

  /** Enunciado do problema, a partir do início da partida; antes disso, {@code 409}. */
  @GetMapping("/{matchId}/problem")
  public MatchProblemResponse problem(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    return MatchProblemResponse.from(problemService.problem(matchId, userId(jwt)));
  }

  @PostMapping("/{matchId}/join")
  public MatchResponse join(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID matchId,
      @Valid @RequestBody(required = false) JoinMatchRequest request) {
    String inviteToken = request == null ? null : request.inviteToken();
    return response(matchRoomService.joinRoom(matchId, userId(jwt), inviteToken));
  }

  /** Confirma que o jogador está pronto; com os dois prontos, a partida inicia. */
  @PostMapping("/{matchId}/ready")
  public MatchResponse ready(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    return response(lifecycleService.confirmReady(matchId, userId(jwt)));
  }

  @PostMapping("/{matchId}/invitations")
  public ResponseEntity<InvitationResponse> renewInvitation(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(InvitationResponse.from(matchRoomService.renewInvitation(matchId, userId(jwt))));
  }

  private MatchResponse response(Match match) {
    return MatchResponse.from(match, clock.instant(), names(match));
  }

  /** Nome de exibição dos jogadores da sala (issue #78), numa única consulta. */
  private Map<UUID, String> names(Match match) {
    return playerNames.displayNames(
        match.getPlayers().stream().map(MatchPlayer::getUserId).toList());
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
