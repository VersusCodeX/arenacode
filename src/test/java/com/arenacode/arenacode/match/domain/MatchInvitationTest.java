package com.arenacode.arenacode.match.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchInvitationTest {

  private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
  private final UUID matchId = UUID.randomUUID();
  private final UUID creator = UUID.randomUUID();

  private MatchInvitation.Issued issue() {
    return MatchInvitation.issue(matchId, creator, NOW, MatchInvitation.DEFAULT_TTL);
  }

  @Test
  void shouldIssueUnguessableTokenAndStoreOnlyItsHash() {
    MatchInvitation.Issued first = issue();
    MatchInvitation.Issued second = issue();

    assertThat(first.rawToken()).hasSize(43).matches("[A-Za-z0-9_-]+");
    assertThat(first.rawToken()).isNotEqualTo(second.rawToken());
    assertThat(first.invitation().getTokenHash())
        .isEqualTo(InviteToken.hash(first.rawToken()))
        .matches("[0-9a-f]{64}")
        .doesNotContain(first.rawToken());
    assertThat(first.invitation().getStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(first.invitation().getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
  }

  @Test
  void shouldBeUsableOnlyBeforeExpiry() {
    MatchInvitation invitation = issue().invitation();

    assertThat(invitation.isUsable(NOW)).isTrue();
    assertThat(invitation.isUsable(invitation.getExpiresAt())).isFalse();
  }

  @Test
  void shouldBeAcceptedOnlyOnce() {
    MatchInvitation invitation = issue().invitation();
    UUID guest = UUID.randomUUID();

    invitation.accept(guest, NOW);

    assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
    assertThat(invitation.getAcceptedBy()).isEqualTo(guest);
    assertThat(invitation.getAcceptedAt()).isEqualTo(NOW);
    assertThat(invitation.isUsable(NOW)).isFalse();
    assertThatThrownBy(() -> invitation.accept(UUID.randomUUID(), NOW))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void shouldNotAcceptExpiredInvitation() {
    MatchInvitation invitation = issue().invitation();

    assertThatThrownBy(() -> invitation.accept(UUID.randomUUID(), invitation.getExpiresAt()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void shouldRevokePendingInvitationOnly() {
    MatchInvitation invitation = issue().invitation();

    invitation.revoke();

    assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.REVOKED);
    assertThat(invitation.isUsable(NOW)).isFalse();
    assertThatThrownBy(invitation::revoke).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void shouldRejectBlankTokenHash() {
    assertThatThrownBy(() -> InviteToken.hash(" ")).isInstanceOf(IllegalArgumentException.class);
  }
}
