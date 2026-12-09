package com.arenacode.arenacode.submission.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.support.ArenaTestApi;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** API de submissões (issue #38): fila, autorização, limites, idempotência e consulta. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class SubmissionIntegrationTest {

  private static final String SOURCE = "class Main { public static void main(String[] a) {} }";

  @Autowired private MockMvc mockMvc;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private EntityManager entityManager;

  private ArenaTestApi api;
  private UUID problemId;
  private String alice;
  private String bob;
  private String carol;

  @BeforeEach
  void setUp() throws Exception {
    api = new ArenaTestApi(mockMvc, jdbcTemplate);
    problemId = api.playableProblem(3);
    alice = api.guest("Alice");
    bob = api.guest("Bob");
    carol = api.guest("Carol");
  }

  private ResultActions submit(String token, String matchId, String language, String source)
      throws Exception {
    return submit(token, matchId, language, source, null);
  }

  private ResultActions submit(
      String token, String matchId, String language, String source, String idempotencyKey)
      throws Exception {
    var request =
        post("/api/v1/submissions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"matchId\":\""
                    + matchId
                    + "\",\"language\":\""
                    + language
                    + "\",\"sourceCode\":"
                    + quote(source)
                    + "}");
    if (idempotencyKey != null) {
      request.header("Idempotency-Key", idempotencyKey);
    }
    return mockMvc.perform(request);
  }

  private static String quote(String text) {
    return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
  }

  private ResultActions getSubmission(String token, String submissionId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/submissions/{id}", submissionId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  /** Altera o banco por SQL, como o worker, e descarta as entidades já carregadas pelo JPA. */
  private void sql(String statement, Object... args) {
    entityManager.flush();
    jdbcTemplate.update(statement, args);
    entityManager.clear();
  }

  private int submissionsOf(String matchId) {
    Integer rows =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM submissions WHERE match_id = ?::uuid", Integer.class, matchId);
    return rows == null ? 0 : rows;
  }

  @Test
  void playerShouldQueueSubmissionInActiveMatch() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    JsonNode body =
        api.json(
            submit(alice, matchId, "JAVA_21", SOURCE)
                .andExpect(status().isAccepted())
                .andExpect(
                    header()
                        .string(
                            HttpHeaders.LOCATION,
                            org.hamcrest.Matchers.startsWith("/api/v1/submissions/")))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.language").value("JAVA_21"))
                .andExpect(jsonPath("$.problemId").value(problemId.toString()))
                .andExpect(jsonPath("$.result").isEmpty())
                .andExpect(jsonPath("$.sourceCode").doesNotExist()));

    String stored =
        jdbcTemplate.queryForObject(
            "SELECT status FROM submissions WHERE id = ?::uuid",
            String.class,
            body.get("id").asText());
    assertThat(stored).isEqualTo("QUEUED");
  }

  @Test
  void shouldRefuseLanguagesOutsidePhaseOne() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    submit(alice, matchId, "PYTHON_3", "print(1)")
        .andExpect(status().isUnprocessableContent())
        .andExpect(
            jsonPath("$.detail")
                .value("Language PYTHON_3 is not supported yet; supported languages: JAVA_21"));
    submit(alice, matchId, "COBOL", SOURCE).andExpect(status().isBadRequest());
    assertThat(submissionsOf(matchId)).isZero();
  }

  @Test
  void shouldValidateSourceCode() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    submit(alice, matchId, "JAVA_21", "   ").andExpect(status().isBadRequest());
    submit(alice, matchId, "JAVA_21", "x".repeat(64 * 1024 + 1))
        .andExpect(status().isUnprocessableContent());
    submit(alice, matchId, "JAVA_21", "x".repeat(64 * 1024)).andExpect(status().isAccepted());
  }

  @Test
  void onlyPlayersOfAnActiveMatchShouldSubmit() throws Exception {
    String publicMatch = api.activeMatch(alice, bob, "PUBLIC");
    submit(carol, publicMatch, "JAVA_21", SOURCE)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Only players of this match can submit"));

    String waitingRoom = api.createRoom(carol, "PRIVATE").at("/match/id").asText();
    submit(alice, waitingRoom, "JAVA_21", SOURCE).andExpect(status().isNotFound());
    submit(carol, waitingRoom, "JAVA_21", SOURCE)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.detail").value("Match is not accepting submissions"));

    submit(alice, UUID.randomUUID().toString(), "JAVA_21", SOURCE).andExpect(status().isNotFound());
  }

  @Test
  void matchShouldStopAcceptingSubmissionsWhenTimeIsUp() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");
    sql(
        "UPDATE matches SET started_at = started_at - INTERVAL '30 minutes' WHERE id = ?::uuid",
        matchId);

    submit(alice, matchId, "JAVA_21", SOURCE).andExpect(status().isConflict());
  }

  @Test
  void resubmittingTooSoonShouldBeRateLimited() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");
    submit(alice, matchId, "JAVA_21", SOURCE).andExpect(status().isAccepted());

    submit(alice, matchId, "JAVA_21", SOURCE)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
        .andExpect(jsonPath("$.type").value("https://arenacode.dev/problems/too-many-requests"));
    // O limite é por jogador: o oponente envia normalmente.
    submit(bob, matchId, "JAVA_21", SOURCE).andExpect(status().isAccepted());

    sql(
        "UPDATE submissions SET submitted_at = submitted_at - INTERVAL '5 seconds'"
            + " WHERE match_id = ?::uuid",
        matchId);
    submit(alice, matchId, "JAVA_21", SOURCE).andExpect(status().isAccepted());
  }

  @Test
  void repeatedIdempotencyKeyShouldReturnTheSameSubmission() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    String firstId =
        api.json(
                submit(alice, matchId, "JAVA_21", SOURCE, "try-1").andExpect(status().isAccepted()))
            .get("id")
            .asText();
    String replayId =
        api.json(submit(alice, matchId, "JAVA_21", SOURCE, "try-1").andExpect(status().isOk()))
            .get("id")
            .asText();

    assertThat(replayId).isEqualTo(firstId);
    assertThat(submissionsOf(matchId)).isOne();
    // A chave é por usuário: a mesma chave de outro jogador cria outra submissão.
    submit(bob, matchId, "JAVA_21", SOURCE, "try-1").andExpect(status().isAccepted());
    submit(alice, UUID.randomUUID().toString(), "JAVA_21", SOURCE, "try-1")
        .andExpect(status().isConflict());
  }

  @Test
  void shouldRejectMalformedIdempotencyKey() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");

    submit(alice, matchId, "JAVA_21", SOURCE, "has space").andExpect(status().isBadRequest());
    submit(alice, matchId, "JAVA_21", SOURCE, "k".repeat(101)).andExpect(status().isBadRequest());
  }

  @Test
  void ownerShouldSeeStatusAndResult() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");
    String submissionId = api.json(submit(alice, matchId, "JAVA_21", SOURCE)).get("id").asText();

    getSubmission(alice, submissionId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("QUEUED"))
        .andExpect(jsonPath("$.result").isEmpty());

    // Simula o worker (#40): reivindica e grava o resultado.
    sql(
        "UPDATE submissions SET status = 'RUNNING', claimed_at = NOW(), execution_attempts = 1"
            + " WHERE id = ?::uuid",
        submissionId);
    sql(
        "INSERT INTO execution_results (id, submission_id, verdict, tests_total, tests_passed,"
            + " execution_ms, memory_kb) VALUES (gen_random_uuid(), ?::uuid, 'WRONG_ANSWER', 3, 2,"
            + " 140, 51200)",
        submissionId);
    sql(
        "UPDATE submissions SET status = 'WRONG_ANSWER', evaluated_at = NOW() WHERE id = ?::uuid",
        submissionId);

    getSubmission(alice, submissionId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("WRONG_ANSWER"))
        .andExpect(jsonPath("$.evaluatedAt").isNotEmpty())
        .andExpect(jsonPath("$.result.verdict").value("WRONG_ANSWER"))
        .andExpect(jsonPath("$.result.testsPassed").value(2))
        .andExpect(jsonPath("$.result.testsTotal").value(3))
        .andExpect(jsonPath("$.result.executionMs").value(140));
  }

  @Test
  void otherUsersShouldNotSeeTheSubmission() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");
    String submissionId = api.json(submit(alice, matchId, "JAVA_21", SOURCE)).get("id").asText();

    getSubmission(bob, submissionId).andExpect(status().isNotFound());
    getSubmission(alice, UUID.randomUUID().toString()).andExpect(status().isNotFound());
  }

  @Test
  void terminalStatusShouldBeImmutableInTheDatabase() throws Exception {
    String matchId = api.activeMatch(alice, bob, "PUBLIC");
    String submissionId = api.json(submit(alice, matchId, "JAVA_21", SOURCE)).get("id").asText();
    sql(
        "UPDATE submissions SET status = 'SYSTEM_ERROR', evaluated_at = NOW() WHERE id = ?::uuid",
        submissionId);

    assertThatThrownBy(
            () ->
                sql(
                    "UPDATE submissions SET status = 'QUEUED', evaluated_at = NULL"
                        + " WHERE id = ?::uuid",
                    submissionId))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("terminal status");
  }

  @Test
  void shouldRequireAuthentication() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/submissions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"matchId\":\"" + UUID.randomUUID() + "\"}"))
        .andExpect(status().isUnauthorized());
  }
}
