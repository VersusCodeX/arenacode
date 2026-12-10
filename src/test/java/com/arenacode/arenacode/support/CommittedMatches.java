package com.arenacode.arenacode.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Partidas gravadas de verdade, para testes que não podem rodar numa transação revertida (vários
 * threads, outro processo, Redis). {@link #cleanUp()} apaga tudo o que foi criado; chame-o num
 * {@code finally} ou {@code @AfterEach}.
 */
public final class CommittedMatches {

  private final ArenaTestApi api;
  private final JdbcTemplate jdbcTemplate;
  private final List<UUID> problems = new ArrayList<>();
  private final List<UUID> users = new ArrayList<>();

  public CommittedMatches(MockMvc mockMvc, JdbcTemplate jdbcTemplate) {
    this.api = new ArenaTestApi(mockMvc, jdbcTemplate);
    this.jdbcTemplate = jdbcTemplate;
  }

  public ArenaTestApi api() {
    return api;
  }

  /** Partida {@code ACTIVE} entre dois convidados, num problema com {@code tests} casos. */
  public ActiveMatch activeMatch(int tests) throws Exception {
    UUID problemId = api.playableProblem(tests);
    problems.add(problemId);
    String first = api.guest("Alice");
    String second = api.guest("Bob");
    UUID matchId = UUID.fromString(api.activeMatch(first, second, "PUBLIC"));
    List<UUID> players =
        jdbcTemplate.queryForList(
            "SELECT user_id FROM match_players WHERE match_id = ? ORDER BY side",
            UUID.class,
            matchId);
    users.addAll(players);
    List<UUID> testCases =
        jdbcTemplate.queryForList(
            "SELECT id FROM test_cases WHERE problem_id = ? ORDER BY ordinal",
            UUID.class,
            problemId);
    return new ActiveMatch(
        matchId, problemId, players.get(0), first, players.get(1), second, testCases);
  }

  /** Insere uma submissão {@code QUEUED} com a data de envio dada. */
  public UUID queuedSubmission(ActiveMatch match, UUID userId, String source, Instant submittedAt) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO submissions (id, match_id, user_id, problem_id, language, source_code,"
            + " status, submitted_at) VALUES (?, ?, ?, ?, 'JAVA_21', ?, 'QUEUED', ?)",
        id,
        match.matchId(),
        userId,
        match.problemId(),
        source,
        Timestamp.from(submittedAt));
    return id;
  }

  public void cleanUp() {
    // Partidas antes de usuários: match_players referencia users sem cascata. Submissões,
    // resultados e eventos caem com a partida.
    for (UUID problemId : problems) {
      jdbcTemplate.update("DELETE FROM matches WHERE problem_id = ?", problemId);
      jdbcTemplate.update("DELETE FROM problems WHERE id = ?", problemId);
    }
    for (UUID userId : users) {
      jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
    }
    problems.clear();
    users.clear();
  }

  public record ActiveMatch(
      UUID matchId,
      UUID problemId,
      UUID firstUserId,
      String firstToken,
      UUID secondUserId,
      String secondToken,
      List<UUID> testCaseIds) {}
}
