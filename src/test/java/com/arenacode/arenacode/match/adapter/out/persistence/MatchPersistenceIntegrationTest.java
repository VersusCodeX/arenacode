package com.arenacode.arenacode.match.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.arenacode.arenacode.match.application.MatchRepository;
import com.arenacode.arenacode.match.domain.Match;
import com.arenacode.arenacode.match.domain.MatchPlayer;
import com.arenacode.arenacode.match.domain.MatchPlayerResult;
import com.arenacode.arenacode.match.domain.MatchStatus;
import com.arenacode.arenacode.match.domain.MatchVisibility;
import com.arenacode.arenacode.match.domain.PlayerSide;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class MatchPersistenceIntegrationTest {

  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

  @Autowired private MatchRepository matchRepository;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private EntityManager entityManager;

  private UUID problemId;
  private UUID alice;
  private UUID bob;
  private UUID carol;

  @BeforeEach
  void setUp() {
    problemId = insertProblem();
    alice = insertGuest("Alice");
    bob = insertGuest("Bob");
    carol = insertGuest("Carol");
  }

  private UUID insertGuest(String name) {
    return jdbcTemplate.queryForObject(
        "INSERT INTO users (display_name, status, is_guest) VALUES (?, 'GUEST', TRUE) RETURNING id",
        UUID.class,
        name);
  }

  private UUID insertProblem() {
    return jdbcTemplate.queryForObject(
        "INSERT INTO problems (slug, title, statement, difficulty) VALUES (?, 'Soma',"
            + " 'Some dois inteiros.', 'EASY') RETURNING id",
        UUID.class,
        "match-test-" + UUID.randomUUID());
  }

  private Match newMatch() {
    return Match.create(problemId, MatchVisibility.PRIVATE, Match.DEFAULT_DURATION, alice, NOW);
  }

  private Match savedMatchWith(UUID first, UUID second) {
    Match match = newMatch();
    match.addPlayer(first, PlayerSide.PLAYER_ONE, 1000, NOW);
    if (second != null) {
      match.addPlayer(second, PlayerSide.PLAYER_TWO, 1000, NOW);
    }
    return matchRepository.save(match);
  }

  private Match reload(UUID id) {
    entityManager.clear();
    return matchRepository.findById(id).orElseThrow();
  }

  @Test
  void shouldPersistAndRestoreMatchWithPlayers() {
    Match saved = savedMatchWith(alice, bob);

    Match loaded = reload(saved.getId());

    assertThat(loaded.getStatus()).isEqualTo(MatchStatus.READY);
    assertThat(loaded.getProblemId()).isEqualTo(problemId);
    assertThat(loaded.getVisibility()).isEqualTo(MatchVisibility.PRIVATE);
    assertThat(loaded.getDuration()).isEqualTo(Duration.ofMinutes(30));
    assertThat(loaded.getCreatedBy()).isEqualTo(alice);
    assertThat(loaded.getCreatedAt()).isEqualTo(NOW);
    assertThat(loaded.getVersion()).isNotNull();
    assertThat(loaded.getPlayers())
        .extracting(MatchPlayer::getUserId, MatchPlayer::getSide, MatchPlayer::getResult)
        .containsExactly(
            tuple(alice, PlayerSide.PLAYER_ONE, MatchPlayerResult.PENDING),
            tuple(bob, PlayerSide.PLAYER_TWO, MatchPlayerResult.PENDING));
  }

  @Test
  void shouldPersistReadyConfirmationsAndStartTogether() {
    Match match = savedMatchWith(alice, bob);
    match.confirmReady(alice, NOW.plusSeconds(5));
    match = matchRepository.save(match);
    match.confirmReady(bob, NOW.plusSeconds(9));
    matchRepository.save(match);

    Match loaded = reload(match.getId());
    assertThat(loaded.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    assertThat(loaded.getStartedAt()).isEqualTo(NOW.plusSeconds(9));
    assertThat(loaded.getPlayers())
        .extracting(MatchPlayer::getUserId, MatchPlayer::getReadyAt)
        .containsExactly(tuple(alice, NOW.plusSeconds(5)), tuple(bob, NOW.plusSeconds(9)));
  }

  @Test
  void readyConfirmationShouldNotPrecedeJoining() {
    Match match = savedMatchWith(alice, bob);
    entityManager.clear();

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE match_players SET ready_at = joined_at - INTERVAL '1 second'"
                        + " WHERE match_id = ?",
                    match.getId()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldPersistLifecycleAndIncrementVersion() {
    Match match = savedMatchWith(alice, bob);
    long initialVersion = match.getVersion();

    match.start(NOW);
    match = matchRepository.save(match);
    match.beginFinishing();
    match = matchRepository.save(match);
    match.finishWithWinner(bob, NOW.plusSeconds(300));
    matchRepository.save(match);

    Match loaded = reload(match.getId());
    assertThat(loaded.getStatus()).isEqualTo(MatchStatus.FINISHED);
    assertThat(loaded.getStartedAt()).isEqualTo(NOW);
    assertThat(loaded.getFinishedAt()).isEqualTo(NOW.plusSeconds(300));
    assertThat(loaded.getVersion()).isGreaterThan(initialVersion);
    assertThat(loaded.findPlayer(bob))
        .get()
        .extracting(MatchPlayer::getResult)
        .isEqualTo(MatchPlayerResult.WIN);
    assertThat(loaded.findPlayer(alice))
        .get()
        .extracting(MatchPlayer::getResult)
        .isEqualTo(MatchPlayerResult.LOSS);
  }

  @Test
  void shouldRejectStaleVersion() {
    Match saved = savedMatchWith(alice, null);
    Match stale = reload(saved.getId());
    Match current = reload(saved.getId());
    current.addPlayer(bob, PlayerSide.PLAYER_TWO, 1000, NOW);
    matchRepository.save(current);
    entityManager.clear();

    stale.cancel(NOW);

    assertThatThrownBy(() -> matchRepository.save(stale))
        .isInstanceOf(OptimisticLockingFailureException.class);
  }

  @Test
  void databaseShouldRejectPlayerInTwoMatchesInProgress() {
    savedMatchWith(alice, null);

    Match other = newMatch();
    other.addPlayer(alice, PlayerSide.PLAYER_ONE, 1000, NOW);

    assertThatThrownBy(() -> matchRepository.save(other))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("match_players_one_in_progress_per_user_idx");
  }

  @Test
  void databaseShouldAllowNewMatchAfterPreviousOneEnded() {
    Match first = savedMatchWith(alice, bob);
    first.start(NOW);
    first.beginFinishing();
    first.finishAsDraw(NOW.plusSeconds(60));
    matchRepository.save(first);

    Match second = savedMatchWith(alice, carol);

    assertThat(reload(second.getId()).getStatus()).isEqualTo(MatchStatus.READY);
    assertThat(inProgressFlag(first.getId(), alice)).isFalse();
    assertThat(inProgressFlag(second.getId(), alice)).isTrue();
  }

  @Test
  void databaseShouldEnforceRuleEvenWithoutTheDomain() {
    savedMatchWith(alice, null);
    Match other = matchRepository.save(newMatch());

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO match_players (match_id, user_id, side) VALUES (?, ?,"
                        + " 'PLAYER_ONE')",
                    other.getId(),
                    alice))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void databaseShouldRejectExpiredMatchThatStarted() {
    Match match = savedMatchWith(alice, bob);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE matches SET status = 'EXPIRED', started_at = NOW(), finished_at ="
                        + " NOW() WHERE id = ?",
                    match.getId()))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("matches_expired_not_started_check");
  }

  private boolean inProgressFlag(UUID matchId, UUID userId) {
    return Boolean.TRUE.equals(
        jdbcTemplate.queryForObject(
            "SELECT in_progress FROM match_players WHERE match_id = ? AND user_id = ?",
            Boolean.class,
            matchId,
            userId));
  }
}
