package com.arenacode.arenacode.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Atalhos de testes de integração: problema jogável, convidados e partidas pela API. */
public final class ArenaTestApi {

  private final MockMvc mockMvc;
  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public ArenaTestApi(MockMvc mockMvc, JdbcTemplate jdbcTemplate) {
    this.mockMvc = mockMvc;
    this.jdbcTemplate = jdbcTemplate;
  }

  /** Problema publicado com {@code privateTests} casos de teste privados habilitados. */
  public UUID playableProblem(int privateTests) {
    UUID problemId =
        jdbcTemplate.queryForObject(
            "INSERT INTO problems (slug, title, statement, difficulty, status, published_at)"
                + " VALUES (?, 'Soma', 'Some dois inteiros.', 'EASY', 'PUBLISHED', NOW())"
                + " RETURNING id",
            UUID.class,
            "it-" + UUID.randomUUID());
    for (int ordinal = 1; ordinal <= privateTests; ordinal++) {
      jdbcTemplate.update(
          "INSERT INTO test_cases (problem_id, ordinal, input, expected_output, visibility)"
              + " VALUES (?, ?, '1 2', '3', 'PRIVATE')",
          problemId,
          ordinal);
    }
    return problemId;
  }

  /** Token de acesso de uma sessão convidada. */
  public String guest(String displayName) throws Exception {
    return json(mockMvc
            .perform(
                post("/api/v1/auth/guest")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"displayName\":\"" + displayName + "\"}"))
            .andExpect(status().isCreated()))
        .get("accessToken")
        .asText();
  }

  /** Cria a sala e devolve a resposta completa ({@code match} e {@code invitation}). */
  public JsonNode createRoom(String token, String visibility) throws Exception {
    return json(
        mockMvc
            .perform(
                post("/api/v1/matches")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"visibility\":\"" + visibility + "\"}"))
            .andExpect(status().isCreated()));
  }

  public ResultActions join(String token, String matchId, String inviteToken) throws Exception {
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

  public ResultActions ready(String token, String matchId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/matches/{id}/ready", matchId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  /** Partida {@code ACTIVE} entre os dois jogadores; devolve o id. */
  public String activeMatch(String first, String second, String visibility) throws Exception {
    JsonNode room = createRoom(first, visibility);
    String matchId = room.at("/match/id").asText();
    String inviteToken = room.at("/invitation/inviteToken").asText(null);
    join(second, matchId, inviteToken).andExpect(status().isOk());
    ready(first, matchId).andExpect(status().isOk());
    ready(second, matchId).andExpect(status().isOk());
    return matchId;
  }

  public JsonNode json(ResultActions actions) throws Exception {
    return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
  }
}
