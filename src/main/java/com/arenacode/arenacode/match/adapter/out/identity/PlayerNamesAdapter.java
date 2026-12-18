package com.arenacode.arenacode.match.adapter.out.identity;

import com.arenacode.arenacode.identity.application.UserDisplayNameQuery;
import com.arenacode.arenacode.match.application.PlayerNames;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Implementa {@link PlayerNames} pela interface pública do módulo identity. */
@Component
class PlayerNamesAdapter implements PlayerNames {

  private final UserDisplayNameQuery displayNameQuery;

  PlayerNamesAdapter(UserDisplayNameQuery displayNameQuery) {
    this.displayNameQuery = displayNameQuery;
  }

  @Override
  public Map<UUID, String> displayNames(Collection<UUID> userIds) {
    return displayNameQuery.displayNames(userIds);
  }
}
