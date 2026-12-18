package com.arenacode.arenacode.match.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class MatchRoomIntegrationTest {

  @Autowired private MockMvc mockMvc;

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Autowired private JdbcTemplate jdbcTemplate;

  private String alice;
  private String bob;
  private String carol;

  @BeforeEach
  void setUp() throws Exception {
    insertPlayableProblem();
    alice = guestToken("Alice");
    bob = guestToken("Bob");
    carol = guestToken("Carol");
  }

  private void insertPlayableProblem() {
    UUID problemId =
        jdbcTemplate.queryForObject(
            "INSERT INTO problems (slug, title, statement, difficulty, status, published_at)"
                + " VALUES (?, 'Soma', 'Some dois inteiros.', 'EASY', 'PUBLISHED', NOW())"
                + " RETURNING id",
            UUID.class,
            "room-test-" + UUID.randomUUID());
    jdbcTemplate.update(
        "INSERT INTO test_cases (problem_id, ordinal, input, expected_output, visibility)"
            + " VALUES (?, 1, '1 2', '3', 'PRIVATE')",
        problemId);
  }

  private String guestToken(String name) throws Exception {
    String body =
        mockMvc
            .perform(
                post("/api/v1/auth/guest")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"displayName\":\"" + name + "\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(body).get("accessToken").asText();
  }

  private ResultActions createRoom(String token, String visibility) throws Exception {
    return mockMvc.perform(
        post("/api/v1/matches")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":\"" + visibility + "\"}"));
  }

  private JsonNode created(String token, String visibility) throws Exception {
    return json(createRoom(token, visibility).andExpect(status().isCreated()));
  }

  private ResultActions join(String token, String matchId, String inviteToken) throws Exception {
    var request =
        post("/api/v1/matches/{id}/join", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    if (inviteToken != null) {
      request
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"inviteToken\":\"" + inviteToken + "\"}");
    }
    return mockMvc.perform(request);
  }

  private ResultActions getRoom(String token, String matchId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/matches/{id}", matchId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private JsonNode json(ResultActions actions) throws Exception {
    return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
  }

  @Test
  void guestShouldCreatePublicRoomAsFirstPlayer() throws Exception {
    createRoom(alice, "PUBLIC")
        .andExpect(status().isCreated())
        .andExpect(
            header()
                .string(HttpHeaders.LOCATION, org.hamcrest.Matchers.startsWith("/api/v1/matches/")))
        .andExpect(jsonPath("$.match.status").value("WAITING_FOR_PLAYERS"))
        .andExpect(jsonPath("$.match.visibility").value("PUBLIC"))
        .andExpect(jsonPath("$.match.durationSeconds").value(1800))
        .andExpect(jsonPath("$.match.problemId").isEmpty())
        .andExpect(jsonPath("$.match.players.length()").value(1))
        .andExpect(jsonPath("$.match.players[0].side").value("PLAYER_ONE"))
        .andExpect(jsonPath("$.match.players[0].displayName").value("Alice"))
        .andExpect(jsonPath("$.invitation").isEmpty());
  }

  @Test
  void secondPlayerShouldJoinPublicRoomWithoutSeeingTheProblemYet() throws Exception {
    String matchId = created(alice, "PUBLIC").at("/match/id").asText();

    join(bob, matchId, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY"))
        .andExpect(jsonPath("$.players[1].side").value("PLAYER_TWO"))
        .andExpect(jsonPath("$.players[1].ready").value(false))
        .andExpect(jsonPath("$.players[0].displayName").value("Alice"))
        .andExpect(jsonPath("$.players[1].displayName").value("Bob"))
        .andExpect(jsonPath("$.problemId").isEmpty());
  }

  @Test
  void privateRoomShouldReturnInviteTokenAndStoreOnlyItsHash() throws Exception {
    JsonNode room = created(alice, "PRIVATE");
    String token = room.at("/invitation/inviteToken").asText();

    assertThat(token).hasSize(43);
    assertThat(room.at("/invitation/expiresAt").asText()).isNotBlank();
    Integer rawTokenRows =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM match_invitations WHERE token_hash = ?", Integer.class, token);
    assertThat(rawTokenRows).isZero();
  }

  @Test
  void secondPlayerShouldJoinPrivateRoomByInviteLink() throws Exception {
    JsonNode room = created(alice, "PRIVATE");
    String matchId = room.at("/match/id").asText();
    String token = room.at("/invitation/inviteToken").asText();

    join(bob, matchId, token)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY"));

    String status =
        jdbcTemplate.queryForObject(
            "SELECT status FROM match_invitations WHERE match_id = ?::uuid", String.class, matchId);
    assertThat(status).isEqualTo("ACCEPTED");
  }

  @Test
  void privateRoomShouldBeHiddenWithoutValidInvite() throws Exception {
    String matchId = created(alice, "PRIVATE").at("/match/id").asText();

    getRoom(bob, matchId)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("https://arenacode.dev/problems/resource-not-found"));
    join(bob, matchId, null).andExpect(status().isNotFound());
    join(bob, matchId, "not-a-valid-token").andExpect(status().isNotFound());
  }

  @Test
  void inviteTokenShouldOnlyWorkForItsOwnRoom() throws Exception {
    String tokenForAliceRoom = created(alice, "PRIVATE").at("/invitation/inviteToken").asText();
    String bobRoom = created(bob, "PRIVATE").at("/match/id").asText();

    join(carol, bobRoom, tokenForAliceRoom).andExpect(status().isNotFound());
  }

  @Test
  void shouldRefuseThirdPlayer() throws Exception {
    String matchId = created(alice, "PUBLIC").at("/match/id").asText();
    join(bob, matchId, null).andExpect(status().isOk());

    join(carol, matchId, null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("https://arenacode.dev/problems/conflict"));
  }

  @Test
  void usedInviteShouldNotAdmitAnotherPlayer() throws Exception {
    JsonNode room = created(alice, "PRIVATE");
    String matchId = room.at("/match/id").asText();
    String token = room.at("/invitation/inviteToken").asText();
    join(bob, matchId, token).andExpect(status().isOk());

    join(carol, matchId, token).andExpect(status().isNotFound());
  }

  @Test
  void shouldRefusePlayerAlreadyInMatchInProgress() throws Exception {
    created(alice, "PUBLIC");
    String bobRoom = created(bob, "PUBLIC").at("/match/id").asText();

    createRoom(alice, "PUBLIC").andExpect(status().isConflict());
    join(alice, bobRoom, null)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("User is already in a match in progress"));
  }

  @Test
  void joiningAgainShouldBeIdempotentForExistingPlayer() throws Exception {
    String matchId = created(alice, "PUBLIC").at("/match/id").asText();

    join(alice, matchId, null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WAITING_FOR_PLAYERS"))
        .andExpect(jsonPath("$.players.length()").value(1));
  }

  @Test
  void renewedInviteShouldReplaceThePreviousOne() throws Exception {
    JsonNode room = created(alice, "PRIVATE");
    String matchId = room.at("/match/id").asText();
    String oldToken = room.at("/invitation/inviteToken").asText();

    String newToken =
        json(mockMvc
                .perform(
                    post("/api/v1/matches/{id}/invitations", matchId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
                .andExpect(status().isCreated()))
            .get("inviteToken")
            .asText();

    assertThat(newToken).isNotEqualTo(oldToken);
    join(bob, matchId, oldToken).andExpect(status().isNotFound());
    join(bob, matchId, newToken).andExpect(status().isOk());
  }

  @Test
  void onlyPlayersShouldRenewInvite() throws Exception {
    String matchId = created(alice, "PRIVATE").at("/match/id").asText();

    mockMvc
        .perform(
            post("/api/v1/matches/{id}/invitations", matchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bob))
        .andExpect(status().isNotFound());
  }

  @Test
  void shouldRequireAuthentication() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/matches")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"PUBLIC\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void shouldRejectUnsupportedVisibility() throws Exception {
    createRoom(alice, "UNLISTED").andExpect(status().isBadRequest());
    mockMvc
        .perform(
            post("/api/v1/matches")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void unknownMatchShouldReturnNotFound() throws Exception {
    getRoom(alice, UUID.randomUUID().toString()).andExpect(status().isNotFound());
  }
}
