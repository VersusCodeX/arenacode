package com.arenacode.arenacode.submission.adapter.out.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.arenacode.arenacode.match.application.MatchSweeper;
import com.arenacode.arenacode.support.ArenaTestApi;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * Resultado da partida a partir das submissões (RF03, issues #36 e #38). Os resultados de execução
 * são gravados por SQL, como o worker fará (#40), e o relógio avança por {@link MatchSweeper}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class MatchSubmissionsIntegrationTest {

  private static final int TESTS = 3;

  @Autowired private MockMvc mockMvc;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private EntityManager entityManager;

  @Autowired private MatchSweeper sweeper;

  private final ObjectMapper objectMapper = new ObjectMapper();

  private String alice;
  private String bob;
  private String matchId;
  private UUID aliceId;
  private UUID bobId;

  @BeforeEach
  void setUp() throws Exception {
    ArenaTestApi api = new ArenaTestApi(mockMvc, jdbcTemplate);
    api.playableProblem(TESTS);
    alice = api.guest("Alice");
    bob = api.guest("Bob");
    matchId = api.activeMatch(alice, bob, "PUBLIC");
    JsonNode match = room();
    aliceId = UUID.fromString(match.at("/players/0/userId").asText());
    bobId = UUID.fromString(match.at("/players/1/userId").asText());
  }

  private JsonNode room() throws Exception {
    entityManager.flush();
    entityManager.clear();
    String body =
        mockMvc
            .perform(
                get("/api/v1/matches/{id}", matchId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(body);
  }

  /**
   * Grava uma submissão {@code secondsAfterStart} depois do início da partida. Com {@code verdict}
   * nulo, ela fica na fila; com veredito, já avaliada com {@code passed} testes aprovados.
   */
  private UUID submission(UUID userId, int secondsAfterStart, String verdict, int passed) {
    entityManager.flush();
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO submissions (id, match_id, user_id, problem_id, language, source_code,"
            + " status, submitted_at, evaluated_at)"
            + " SELECT ?, m.id, ?, m.problem_id, 'JAVA_21', 'class Main {}', ?,"
            + " m.started_at + make_interval(secs => ?), CASE WHEN ? THEN NOW() END"
            + " FROM matches m WHERE m.id = ?::uuid",
        id,
        userId,
        verdict == null ? "QUEUED" : verdict,
        secondsAfterStart,
        verdict != null,
        matchId);
    if (verdict != null) {
      recordResult(id, verdict, passed);
    }
    return id;
  }

  private void recordResult(UUID submissionId, String verdict, int passed) {
    jdbcTemplate.update(
        "INSERT INTO execution_results (id, submission_id, verdict, tests_total, tests_passed)"
            + " VALUES (gen_random_uuid(), ?, ?, ?, ?)",
        submissionId,
        verdict,
        TESTS,
        passed);
  }

  private void evaluate(UUID submissionId, String verdict, int passed) {
    recordResult(submissionId, verdict, passed);
    jdbcTemplate.update(
        "UPDATE submissions SET status = ?, evaluated_at = NOW() WHERE id = ?",
        verdict,
        submissionId);
  }

  /** Recua o início da partida e as submissões em 30 minutos: o tempo da partida acabou. */
  private void timeIsUp() {
    entityManager.flush();
    jdbcTemplate.update(
        "UPDATE matches SET started_at = started_at - INTERVAL '30 minutes' WHERE id = ?::uuid",
        matchId);
    jdbcTemplate.update(
        "UPDATE submissions SET submitted_at = submitted_at - INTERVAL '30 minutes'"
            + " WHERE match_id = ?::uuid",
        matchId);
    entityManager.clear();
  }

  private JsonNode sweep() throws Exception {
    entityManager.flush();
    entityManager.clear();
    sweeper.sweep();
    return room();
  }

  private static String resultOf(JsonNode match, int player) {
    return match.at("/players/" + player + "/result").asText();
  }

  @Test
  void acceptedSolutionShouldEndTheMatchWithItsAuthorAsWinner() throws Exception {
    submission(aliceId, 100, "WRONG_ANSWER", 2);
    submission(bobId, 300, "ACCEPTED", TESTS);

    JsonNode match = sweep();

    assertThat(match.get("status").asText()).isEqualTo("FINISHED");
    assertThat(resultOf(match, 0)).isEqualTo("LOSS");
    assertThat(resultOf(match, 1)).isEqualTo("WIN");
  }

  @Test
  void earlierPendingSubmissionShouldHoldTheResult() throws Exception {
    UUID aliceEarlier = submission(aliceId, 200, null, 0);
    submission(bobId, 300, "ACCEPTED", TESTS);

    assertThat(sweep().get("status").asText()).isEqualTo("FINISHING");

    evaluate(aliceEarlier, "ACCEPTED", TESTS);
    JsonNode match = sweep();

    assertThat(match.get("status").asText()).isEqualTo("FINISHED");
    assertThat(resultOf(match, 0)).isEqualTo("WIN");
    assertThat(resultOf(match, 1)).isEqualTo("LOSS");
  }

  @Test
  void timeoutShouldFavorMostPassedTests() throws Exception {
    submission(aliceId, 100, "WRONG_ANSWER", 2);
    submission(bobId, 50, "WRONG_ANSWER", 1);
    timeIsUp();

    JsonNode match = sweep();

    assertThat(match.get("status").asText()).isEqualTo("FINISHED");
    assertThat(resultOf(match, 0)).isEqualTo("WIN");
    assertThat(resultOf(match, 1)).isEqualTo("LOSS");
  }

  @Test
  void timeoutTieShouldFavorWhoReachedTheCountFirst() throws Exception {
    submission(aliceId, 400, "WRONG_ANSWER", 2);
    submission(bobId, 100, "RUNTIME_ERROR", 2);
    timeIsUp();

    JsonNode match = sweep();

    assertThat(resultOf(match, 0)).isEqualTo("LOSS");
    assertThat(resultOf(match, 1)).isEqualTo("WIN");
  }

  @Test
  void systemErrorShouldCountAsZeroPassedTests() throws Exception {
    submission(aliceId, 100, "SYSTEM_ERROR", 2);
    submission(bobId, 200, "WRONG_ANSWER", 1);
    timeIsUp();

    JsonNode match = sweep();

    assertThat(resultOf(match, 0)).isEqualTo("LOSS");
    assertThat(resultOf(match, 1)).isEqualTo("WIN");
  }

  @Test
  void timeoutWithoutPassedTestsShouldDraw() throws Exception {
    submission(aliceId, 100, "COMPILATION_ERROR", 0);
    timeIsUp();

    JsonNode match = sweep();

    assertThat(match.get("status").asText()).isEqualTo("FINISHED");
    assertThat(resultOf(match, 0)).isEqualTo("DRAW");
    assertThat(resultOf(match, 1)).isEqualTo("DRAW");
  }

  @Test
  void pendingSubmissionShouldHoldTheMatchAfterTimeout() throws Exception {
    UUID pending = submission(aliceId, 1700, null, 0);
    timeIsUp();

    assertThat(sweep().get("status").asText()).isEqualTo("FINISHING");

    evaluate(pending, "WRONG_ANSWER", 1);
    JsonNode match = sweep();

    assertThat(match.get("status").asText()).isEqualTo("FINISHED");
    assertThat(resultOf(match, 0)).isEqualTo("WIN");
  }
}
