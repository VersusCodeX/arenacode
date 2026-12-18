package com.arenacode.arenacode.identity.application;

import com.arenacode.arenacode.identity.adapter.out.persistence.UserRepository;
import com.arenacode.arenacode.identity.adapter.out.persistence.UserRepository.DisplayNameView;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta pública do módulo identity para outros módulos: o nome de exibição de cada usuário
 * (issue #78). O nome é dado público do perfil (RF01.4); nada de e-mail, status ou papéis.
 */
@Service
public class UserDisplayNameQuery {

  private final UserRepository userRepository;

  public UserDisplayNameQuery(UserRepository userRepository) {
    this.userRepository = userRepository;
  }

  /**
   * Nome de exibição de cada usuário encontrado, numa única consulta.
   *
   * @return mapa imutável por id; usuários inexistentes ficam de fora
   */
  @Transactional(readOnly = true)
  public Map<UUID, String> displayNames(Collection<UUID> userIds) {
    if (userIds.isEmpty()) {
      return Map.of();
    }
    return userRepository.findDisplayNames(Set.copyOf(userIds)).stream()
        .collect(
            Collectors.toUnmodifiableMap(DisplayNameView::getId, DisplayNameView::getDisplayName));
  }
}
