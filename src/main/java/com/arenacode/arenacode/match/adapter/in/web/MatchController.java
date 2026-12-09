package com.arenacode.arenacode.match.adapter.in.web;

import com.arenacode.arenacode.match.application.MatchRoomService;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import jakarta.validation.Valid;
import java.net.URI;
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

/** Salas 1v1: criar, consultar, entrar e renovar convite. Aceita usuários e convidados. */
@RestController
@RequestMapping("/api/v1/matches")
public class MatchController {

  private final MatchRoomService matchRoomService;

  public MatchController(MatchRoomService matchRoomService) {
    this.matchRoomService = matchRoomService;
  }

  @PostMapping
  public ResponseEntity<CreateMatchResponse> create(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateMatchRequest request) {
    MatchRoomService.CreatedRoom room =
        matchRoomService.createRoom(
            userId(jwt), MatchVisibility.valueOf(request.visibility().name()));
    CreateMatchResponse body =
        new CreateMatchResponse(
            MatchResponse.from(room.match()),
            room.invitation() == null ? null : InvitationResponse.from(room.invitation()));
    return ResponseEntity.created(URI.create("/api/v1/matches/" + room.match().getId())).body(body);
  }

  @GetMapping("/{matchId}")
  public MatchResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    return MatchResponse.from(matchRoomService.getRoom(matchId, userId(jwt)));
  }

  @PostMapping("/{matchId}/join")
  public MatchResponse join(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID matchId,
      @Valid @RequestBody(required = false) JoinMatchRequest request) {
    String inviteToken = request == null ? null : request.inviteToken();
    return MatchResponse.from(matchRoomService.joinRoom(matchId, userId(jwt), inviteToken));
  }

  @PostMapping("/{matchId}/invitations")
  public ResponseEntity<InvitationResponse> renewInvitation(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID matchId) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(InvitationResponse.from(matchRoomService.renewInvitation(matchId, userId(jwt))));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
