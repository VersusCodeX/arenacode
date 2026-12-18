package com.arenacode.arenacode.match.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.match.application.MatchSweeper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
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

/**
 * Ciclo da partida pela API (issue #36): "pronto", início, timer, fim do tempo e expiração. O
 * relógio avança recuando no banco os horários da partida e chamando {@link MatchSweeper}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class MatchLifecycleIntegrationTest {

  @Autowired private MockMvc mockMvc;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private EntityManager entityManager;

  @Autowired private MatchSweeper sweeper;

  private final ObjectMapper objectMapper = new ObjectMapper();

  private String alice;
  private String bob;
  private String carol;

  @BeforeEach
  void setUp() throws Exception {
    UUID problemId =
        jdbcTemplate.queryForObject(
            "INSERT INTO problems (slug, title, statement, difficulty, status, published_at)"
                + " VALUES (?, 'Soma', 'Some dois inteiros.', 'EASY', 'PUBLISHED', NOW())"
                + " RETURNING id",
            UUID.class,
            "lifecycle-test-" + UUID.randomUUID());
    jdbcTemplate.update(
        "INSERT INTO test_cases (problem_id, ordinal, input, expected_output, visibility)"
            + " VALUES (?, 1, '1 2', '3', 'PRIVATE')",
        problemId);
    alice = guestToken("Alice");
    bob = guestToken("Bob");
    carol = guestToken("Carol");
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

  private JsonNode createRoom(String token, String visibility) throws Exception {
    return json(
        mockMvc
            .perform(
                post("/api/v1/matches")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"visibility\":\"" + visibility + "\"}"))
            .andExpect(status().isCreated()));
  }

  private ResultActions join(String token, String matchId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/matches/{id}/join", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private ResultActions ready(String token, String matchId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/matches/{id}/ready", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private JsonNode room(String token, String matchId) throws Exception {
    return json(
        mockMvc
            .perform(
                get("/api/v1/matches/{id}", matchId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk()));
  }

  private JsonNode json(ResultActions actions) throws Exception {
    return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
  }

  private String fullPublicRoom() throws Exception {
    String matchId = createRoom(alice, "PUBLIC").at("/match/id").asText();
    join(bob, matchId).andExpect(status().isOk());
    return matchId;
  }

  private String activeMatch() throws Exception {
    String matchId = fullPublicRoom();
    ready(alice, matchId).andExpect(status().isOk());
    ready(bob, matchId).andExpect(status().isOk());
    return matchId;
  }

  /** Recua no banco todos os horários da partida, como se {@code elapsed} tivesse passado. */
  private void elapse(String matchId, Duration elapsed) {
    entityManager.flush();
    long seconds = elapsed.toSeconds();
    jdbcTemplate.update(
        "UPDATE matches SET created_at = created_at - make_interval(secs => ?),"
            + " started_at = started_at - make_interval(secs => ?) WHERE id = ?::uuid",
        seconds,
        seconds,
        matchId);
    jdbcTemplate.update(
        "UPDATE match_players SET joined_at = joined_at - make_interval(secs => ?),"
            + " ready_at = ready_at - make_interval(secs => ?) WHERE match_id = ?::uuid",
        seconds,
        seconds,
        matchId);
    jdbcTemplate.update(
        "UPDATE match_invitations SET created_at = created_at - make_interval(secs => ?),"
            + " expires_at = expires_at - make_interval(secs => ?) WHERE match_id = ?::uuid",
        seconds,
        seconds,
        matchId);
    entityManager.clear();
  }

  private void sweep() {
    sweeper.sweep();
    entityManager.flush();
    entityManager.clear();
  }

  @Test
  void matchShouldStartWhenBothPlayersAreReadyAndRevealTheProblem() throws Exception {
    String matchId = fullPublicRoom();

    ready(alice, matchId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY"))
        .andExpect(jsonPath("$.players[0].ready").value(true))
        .andExpect(jsonPath("$.players[1].ready").value(false))
        .andExpect(jsonPath("$.players[0].displayName").value("Alice"))
        .andExpect(jsonPath("$.players[1].displayName").value("Bob"))
        .andExpect(jsonPath("$.problemId").isEmpty())
        .andExpect(jsonPath("$.endsAt").isEmpty());

    JsonNode started = json(ready(bob, matchId).andExpect(status().isOk()));

    assertThat(started.get("status").asText()).isEqualTo("ACTIVE");
    Instant startedAt = Instant.parse(started.get("startedAt").asText());
    Instant endsAt = Instant.parse(started.get("endsAt").asText());
    Instant serverTime = Instant.parse(started.get("serverTime").asText());
    assertThat(Duration.between(startedAt, endsAt)).isEqualTo(Duration.ofMinutes(30));
    assertThat(serverTime).isAfterOrEqualTo(startedAt).isBefore(endsAt);
    String problemId = started.get("problemId").asText();
    assertThat(problemId).isNotBlank().isNotEqualTo("null");
    JsonNode snapshot = room(alice, matchId);
    assertThat(snapshot.get("problemId").asText()).isEqualTo(problemId);
    assertThat(snapshot.at("/players/0/displayName").asText()).isEqualTo("Alice");
    assertThat(snapshot.at("/players/1/displayName").asText()).isEqualTo("Bob");
  }

  @Test
  void repeatedReadyShouldBeIdempotent() throws Exception {
    String matchId = activeMatch();
    String startedAt = room(alice, matchId).get("startedAt").asText();

    ready(alice, matchId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.startedAt").value(startedAt));
  }

  @Test
  void readyShouldRequireAnOpponent() throws Exception {
    String matchId = createRoom(alice, "PUBLIC").at("/match/id").asText();

    ready(alice, matchId)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Match is still waiting for an opponent"));
  }

  @Test
  void onlyPlayersShouldConfirmReady() throws Exception {
    ready(carol, fullPublicRoom()).andExpect(status().isConflict());

    String privateRoom = createRoom(carol, "PRIVATE").at("/match/id").asText();
    ready(alice, privateRoom).andExpect(status().isNotFound());
  }

  @Test
  void matchShouldKeepRunningUntilItsTimeIsUp() throws Exception {
    String matchId = activeMatch();
    elapse(matchId, Duration.ofMinutes(29));

    sweep();

    assertThat(room(alice, matchId).get("status").asText()).isEqualTo("ACTIVE");
  }

  @Test
  void matchShouldFinishWhenTimeIsUpAndRefuseFurtherActions() throws Exception {
    String matchId = activeMatch();
    elapse(matchId, Duration.ofMinutes(30));

    sweep();

    // Sem submissões (adapter provisório até a #38), o fim do tempo termina empatado.
    JsonNode finished = room(alice, matchId);
    assertThat(finished.get("status").asText()).isEqualTo("FINISHED");
    assertThat(finished.get("finishedAt").asText()).isNotBlank().isNotEqualTo("null");
    assertThat(finished.at("/players/0/result").asText()).isEqualTo("DRAW");
    assertThat(finished.at("/players/1/result").asText()).isEqualTo("DRAW");

    ready(alice, matchId).andExpect(status().isConflict());
    join(carol, matchId).andExpect(status().isConflict());
    mockMvc
        .perform(
            post("/api/v1/matches/{id}/invitations", matchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
        .andExpect(status().isConflict());

    // Encerrada, a partida libera os jogadores para outra.
    createRoom(alice, "PUBLIC");
  }

  @Test
  void roomWaitingTooLongShouldExpireAndRevokeItsInvite() throws Exception {
    JsonNode room = createRoom(alice, "PRIVATE");
    String matchId = room.at("/match/id").asText();
    elapse(matchId, Duration.ofHours(24));

    sweep();

    assertThat(room(alice, matchId).get("status").asText()).isEqualTo("EXPIRED");
    String invitationStatus =
        jdbcTemplate.queryForObject(
            "SELECT status FROM match_invitations WHERE match_id = ?::uuid", String.class, matchId);
    assertThat(invitationStatus).isEqualTo("REVOKED");
    createRoom(alice, "PUBLIC");
  }

  @Test
  void fullRoomShouldExpireWhenPlayersDoNotConfirmInTime() throws Exception {
    String matchId = fullPublicRoom();
    ready(alice, matchId).andExpect(status().isOk());
    elapse(matchId, Duration.ofMinutes(5));

    sweep();

    assertThat(room(bob, matchId).get("status").asText()).isEqualTo("EXPIRED");
    ready(bob, matchId).andExpect(status().isConflict());
  }
}
