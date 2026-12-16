package com.arenacode.arenacode.identity.application;

import com.arenacode.arenacode.identity.adapter.out.persistence.RoleRepository;
import com.arenacode.arenacode.identity.adapter.out.persistence.UserRepository;
import com.arenacode.arenacode.identity.config.AdminProperties;
import com.arenacode.arenacode.identity.domain.Role;
import com.arenacode.arenacode.identity.domain.User;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concede {@code ADMIN} às contas de {@link AdminProperties#emails()} na inicialização da API
 * (issue #25). Idempotente; nunca cria contas e ignora convidados. O papel entra no JWT no login,
 * então a conta precisa entrar de novo para usá-lo.
 *
 * <p>Os e-mails não vão para o log, só as contagens.
 */
@Component
@Profile("!worker")
public class AdminAccountsInitializer implements ApplicationRunner {

  static final String ADMIN = "ADMIN";

  private static final Logger log = LoggerFactory.getLogger(AdminAccountsInitializer.class);

  private final AdminProperties properties;
  private final UserRepository userRepository;
  private final RoleRepository roleRepository;

  public AdminAccountsInitializer(
      AdminProperties properties, UserRepository userRepository, RoleRepository roleRepository) {
    this.properties = properties;
    this.userRepository = userRepository;
    this.roleRepository = roleRepository;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (properties.emails().isEmpty()) {
      return;
    }
    Role admin =
        roleRepository
            .findByCode(ADMIN)
            .orElseThrow(() -> new IllegalStateException("Role " + ADMIN + " not seeded"));
    int granted = 0;
    int missing = 0;
    for (String email : properties.emails()) {
      Optional<User> user =
          userRepository.findByEmailIgnoreCase(email.strip()).filter(found -> !found.isGuest());
      if (user.isEmpty()) {
        missing++;
      } else if (!user.get().hasRole(ADMIN)) {
        user.get().addRole(admin);
        userRepository.save(user.get());
        granted++;
      }
    }
    log.info(
        "Admin accounts: {} granted ADMIN now, {} configured e-mail(s) without a registered"
            + " account",
        granted,
        missing);
  }
}
