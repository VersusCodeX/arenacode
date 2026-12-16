package com.arenacode.arenacode.match.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.support.ArenaTestApi;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enunciado do problema para quem acompanha a partida (RF03.2, issue #59): só depois do início, só
 * exemplos públicos habilitados e com a mesma regra de acesso da sala.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class MatchProblemIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  private ArenaTestApi api;
  private UUID problemId;

  @BeforeEach
  void setUp() {
    api = new ArenaTestApi(mockMvc, jdbcTemplate);
    problemId = api.playableProblem(1);
    jdbcTemplate.update(
        "UPDATE problems SET input_specification = 'Dois inteiros.',"
            + " output_specification = 'A soma.', constraints_description = '0 <= a, b <= 10',"
            + " time_limit_ms = 1500, memory_limit_kb = 65536 WHERE id = ?",
        problemId);
    jdbcTemplate.update(
        "UPDATE test_cases SET input = 'secret-input', expected_output = 'secret-output'"
            + " WHERE problem_id = ?",
        problemId);
    testCase(2, "example-input", "example-output", "PUBLIC", true);
    testCase(3, "hidden-input", "hidden-output", "PUBLIC", false);
    UUID tagId =
        jdbcTemplate.queryForObject(
            "INSERT INTO tags (name, normalized_name) VALUES (?, ?) RETURNING id",
            UUID.class,
            "Revealing-Tag",
            "revealing-tag-" + problemId);
    jdbcTemplate.update(
        "INSERT INTO problem_tags (problem_id, tag_id) VALUES (?, ?)", problemId, tagId);
  }

  private void testCase(int ordinal, String input, String output, String visibility, boolean on) {
    jdbcTemplate.update(
        "INSERT INTO test_cases (problem_id, ordinal, input, expected_output, visibility, enabled)"
            + " VALUES (?, ?, ?, ?, ?, ?)",
        problemId,
        ordinal,
        input,
        output,
        visibility,
        on);
  }

  private ResultActions problem(String token, String matchId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/matches/{id}/problem", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  @Test
  void statementShouldOnlyBeRevealedOnceTheMatchStarts() throws Exception {
    String alice = api.guest("Alice");
    String matchId = api.createRoom(alice, "PUBLIC").at("/match/id").asText();

    problem(alice, matchId).andExpect(status().isConflict());

    String bob = api.guest("Bob");
    api.join(bob, matchId, null).andExpect(status().isOk());
    problem(bob, matchId).andExpect(status().isConflict());
  }

  @Test
  void playersShouldGetTheStatementWithPublicExamplesOnly() throws Exception {
    String alice = api.guest("Alice");
    String bob = api.guest("Bob");
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    ResultActions response = problem(bob, matchId).andExpect(status().isOk());
    JsonNode body = api.json(response);

    assertThat(body.get("problemId").asText()).isEqualTo(problemId.toString());
    assertThat(body.get("title").asText()).isEqualTo("Soma");
    assertThat(body.get("statement").asText()).isEqualTo("Some dois inteiros.");
    assertThat(body.get("inputSpecification").asText()).isEqualTo("Dois inteiros.");
    assertThat(body.get("outputSpecification").asText()).isEqualTo("A soma.");
    assertThat(body.get("constraintsDescription").asText()).isEqualTo("0 <= a, b <= 10");
    assertThat(body.get("difficulty").asText()).isEqualTo("EASY");
    assertThat(body.get("timeLimitMs").asInt()).isEqualTo(1500);
    assertThat(body.get("memoryLimitKb").asInt()).isEqualTo(65536);
    assertThat(body.get("examples")).hasSize(1);
    assertThat(body.at("/examples/0/input").asText()).isEqualTo("example-input");
    assertThat(body.at("/examples/0/output").asText()).isEqualTo("example-output");
    assertThat(body.has("tags")).isFalse();
    assertThat(response.andReturn().getResponse().getContentAsString())
        .doesNotContain("secret-", "hidden-", "Revealing-Tag");
    problem(alice, matchId).andExpect(status().isOk());
  }

  @Test
  void accessShouldFollowTheRoomVisibility() throws Exception {
    String carol = api.guest("Carol");
    String publicMatch = api.activeMatch(api.guest("Alice"), api.guest("Bob"), "PUBLIC");
    String dave = api.guest("Dave");
    String privateMatch = api.activeMatch(dave, api.guest("Erin"), "PRIVATE");

    problem(carol, publicMatch).andExpect(status().isOk());
    problem(carol, privateMatch).andExpect(status().isNotFound());
    problem(dave, privateMatch).andExpect(status().isOk());
    problem(carol, UUID.randomUUID().toString()).andExpect(status().isNotFound());
  }

  @Test
  void archivingTheProblemShouldNotTakeItFromAMatchThatAlreadyUsesIt() throws Exception {
    String alice = api.guest("Alice");
    String matchId = api.activeMatch(alice, api.guest("Bob"), "PUBLIC");
    jdbcTemplate.update(
        "UPDATE problems SET status = 'ARCHIVED', archived_at = NOW() WHERE id = ?", problemId);

    problem(alice, matchId).andExpect(status().isOk());
  }
}
