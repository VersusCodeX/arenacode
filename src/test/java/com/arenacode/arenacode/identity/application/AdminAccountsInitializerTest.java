package com.arenacode.arenacode.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.arenacode.arenacode.identity.adapter.out.persistence.RoleRepository;
import com.arenacode.arenacode.identity.adapter.out.persistence.UserRepository;
import com.arenacode.arenacode.identity.config.AdminProperties;
import com.arenacode.arenacode.identity.domain.Role;
import com.arenacode.arenacode.identity.domain.User;
import com.arenacode.arenacode.identity.domain.UserStatus;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Concessão de {@code ADMIN} pela configuração (issue #25). */
class AdminAccountsInitializerTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final RoleRepository roleRepository = mock(RoleRepository.class);
  private final Role admin = new Role("ADMIN");

  @BeforeEach
  void setUp() {
    when(roleRepository.findByCode("ADMIN")).thenReturn(Optional.of(admin));
    when(userRepository.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
  }

  private void run(String... emails) {
    new AdminAccountsInitializer(
            new AdminProperties(Arrays.asList(emails)), userRepository, roleRepository)
        .run(null);
  }

  private static User account(String email, boolean guest) {
    User user = new User("Someone", guest ? UserStatus.GUEST : UserStatus.ACTIVE, guest);
    user.setEmail(email);
    return user;
  }

  @Test
  void registeredAccountShouldBecomeAdmin() {
    User user = account("ana@example.com", false);
    when(userRepository.findByEmailIgnoreCase("ana@example.com")).thenReturn(Optional.of(user));

    run(" ana@example.com ", "nobody@example.com");

    assertThat(user.hasRole("ADMIN")).isTrue();
    verify(userRepository).save(user);
  }

  @Test
  void existingAdminAndGuestsShouldBeLeftAlone() {
    User alreadyAdmin = account("ana@example.com", false);
    alreadyAdmin.addRole(admin);
    User guest = account("guest@example.com", true);
    when(userRepository.findByEmailIgnoreCase("ana@example.com"))
        .thenReturn(Optional.of(alreadyAdmin));
    when(userRepository.findByEmailIgnoreCase("guest@example.com")).thenReturn(Optional.of(guest));

    run("ana@example.com", "guest@example.com");

    assertThat(guest.hasRole("ADMIN")).isFalse();
    verify(userRepository, never()).save(any());
  }

  @Test
  void noConfiguredEmailsShouldDoNothing() {
    new AdminAccountsInitializer(
            new AdminProperties(List.of("", " ")), userRepository, roleRepository)
        .run(null);
    new AdminAccountsInitializer(new AdminProperties(null), userRepository, roleRepository)
        .run(null);

    verifyNoInteractions(userRepository);
  }
}
