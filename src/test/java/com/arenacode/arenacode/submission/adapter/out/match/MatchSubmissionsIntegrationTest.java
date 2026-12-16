package com.arenacode.arenacode.submission.adapter.out.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.arenacode.arenacode.match.application.MatchSweeper;
import com.arenacode.arenacode.support.ArenaTestApi;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.time.Instant;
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
 * Resultado da partida a partir das submissões (RF03, issues #36, #38 e #41): regra de vitória,
 * placar do snapshot e {@code GET /api/v1/matches/{id}/result}. Os resultados de execução são
 * gravados por SQL, como o worker fará (#40), e o relógio avança por {@link MatchSweeper}.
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

  private ResultActions result(String token, String id) throws Exception {
    entityManager.flush();
    entityManager.clear();
    return mockMvc.perform(
        get("/api/v1/matches/{id}/result", id)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private JsonNode finishedResult() throws Exception {
    return objectMapper.readTree(
        result(bob, matchId)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString());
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

    JsonNode result = finishedResult();
    assertThat(result.get("draw").asBoolean()).isTrue();
    assertThat(result.get("winnerUserId").isNull()).isTrue();
    assertThat(result.at("/players/0/testsPassed").asInt()).isZero();
    assertThat(result.at("/players/0/testsTotal").asInt()).isEqualTo(TESTS);
    assertThat(result.at("/players/0/timeMillis").isNull()).isTrue();
    assertThat(result.at("/players/0/submissions/0/status").asText())
        .isEqualTo("COMPILATION_ERROR");
    assertThat(result.at("/players/1/testsTotal").isNull()).isTrue();
    assertThat(result.at("/players/1/submissions")).isEmpty();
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

  @Test
  void snapshotShouldShowEachPlayersProgress() throws Exception {
    submission(aliceId, 100, "WRONG_ANSWER", 2);
    submission(aliceId, 200, null, 0);
    submission(bobId, 150, "SYSTEM_ERROR", 2);

    JsonNode match = room();

    JsonNode first = match.at("/players/0");
    assertThat(first.get("testsPassed").asInt()).isEqualTo(2);
    assertThat(first.get("testsTotal").asInt()).isEqualTo(TESTS);
    assertThat(Instant.parse(first.get("bestPassedAt").asText()))
        .isEqualTo(Instant.parse(match.get("startedAt").asText()).plusSeconds(100));
    assertThat(first.get("lastVerdict").asText()).isEqualTo("WRONG_ANSWER");
    assertThat(first.get("evaluating").asBoolean()).isTrue();
    JsonNode second = match.at("/players/1");
    assertThat(second.get("testsPassed").asInt()).isZero();
    assertThat(second.get("testsTotal").isNull()).isTrue();
    assertThat(second.get("bestPassedAt").isNull()).isTrue();
    assertThat(second.get("lastVerdict").asText()).isEqualTo("SYSTEM_ERROR");
    assertThat(second.get("evaluating").asBoolean()).isFalse();
  }

  @Test
  void resultShouldDetailWinnerTimesAndVerdicts() throws Exception {
    submission(aliceId, 100, "WRONG_ANSWER", 2);
    submission(aliceId, 150, "SYSTEM_ERROR", 0);
    submission(bobId, 300, "ACCEPTED", TESTS);
    sweep();

    JsonNode result = finishedResult();

    assertThat(result.get("matchId").asText()).isEqualTo(matchId);
    assertThat(result.get("winnerUserId").asText()).isEqualTo(bobId.toString());
    assertThat(result.get("draw").asBoolean()).isFalse();
    assertThat(result.get("finishedAt").isTextual()).isTrue();
    JsonNode first = result.at("/players/0");
    assertThat(first.get("userId").asText()).isEqualTo(aliceId.toString());
    assertThat(first.get("result").asText()).isEqualTo("LOSS");
    assertThat(first.get("testsPassed").asInt()).isEqualTo(2);
    assertThat(first.get("timeMillis").asLong()).isEqualTo(100_000);
    assertThat(first.get("submissions")).hasSize(2);
    assertThat(first.at("/submissions/0/status").asText()).isEqualTo("WRONG_ANSWER");
    assertThat(first.at("/submissions/0/elapsedMillis").asLong()).isEqualTo(100_000);
    assertThat(first.at("/submissions/0/testsPassed").asInt()).isEqualTo(2);
    assertThat(first.at("/submissions/0/testsTotal").asInt()).isEqualTo(TESTS);
    assertThat(first.at("/submissions/1/status").asText()).isEqualTo("SYSTEM_ERROR");
    assertThat(first.at("/submissions/1/testsPassed").isNull()).isTrue();
    JsonNode second = result.at("/players/1");
    assertThat(second.get("result").asText()).isEqualTo("WIN");
    assertThat(second.get("testsPassed").asInt()).isEqualTo(TESTS);
    assertThat(second.get("timeMillis").asLong()).isEqualTo(300_000);
    assertThat(result.toString()).doesNotContain("class Main", "sourceCode", "compilerOutput");

    // O enunciado continua disponível depois do fim, para a tela de resultado (#59).
    mockMvc
        .perform(
            get("/api/v1/matches/{id}/problem", matchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + alice))
        .andExpect(status().isOk());
  }

  @Test
  void resultShouldOnlyExistOnceTheMatchFinished() throws Exception {
    submission(bobId, 300, null, 0);

    result(alice, matchId).andExpect(status().isConflict());
  }

  @Test
  void resultOfAPrivateMatchShouldBeHiddenFromOthers() throws Exception {
    ArenaTestApi api = new ArenaTestApi(mockMvc, jdbcTemplate);
    String carol = api.guest("Carol");
    String privateMatch = api.activeMatch(carol, api.guest("Dave"), "PRIVATE");

    result(alice, privateMatch).andExpect(status().isNotFound());
    result(carol, privateMatch).andExpect(status().isConflict());
  }
}
