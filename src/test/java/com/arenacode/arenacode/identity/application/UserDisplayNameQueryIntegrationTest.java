package com.arenacode.arenacode.identity.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class UserDisplayNameQueryIntegrationTest {

  @Autowired private UserDisplayNameQuery query;

  @Autowired private JdbcTemplate jdbcTemplate;

  private UUID user(String displayName) {
    return jdbcTemplate.queryForObject(
        "INSERT INTO users (display_name, status, is_guest) VALUES (?, 'GUEST', true) RETURNING id",
        UUID.class,
        displayName);
  }

  @Test
  void shouldReturnTheDisplayNameOfEachUserFound() {
    UUID alice = user("Alice");
    UUID bob = user("Bob");
    UUID unknown = UUID.randomUUID();

    Map<UUID, String> names = query.displayNames(List.of(alice, bob, unknown, alice));

    assertThat(names).containsOnly(Map.entry(alice, "Alice"), Map.entry(bob, "Bob"));
  }

  @Test
  void shouldReturnAnEmptyMapWithoutIds() {
    assertThat(query.displayNames(List.of())).isEmpty();
  }
}
