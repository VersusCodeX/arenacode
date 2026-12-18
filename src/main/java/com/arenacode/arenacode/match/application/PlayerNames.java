package com.arenacode.arenacode.match.application;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port de saída para o nome de exibição dos jogadores (issue #78), implementado sobre o módulo
 * identity.
 */
public interface PlayerNames {

  /**
   * Nome de exibição de cada jogador encontrado.
   *
   * @return mapa por id; jogadores sem usuário ficam de fora
   */
  Map<UUID, String> displayNames(Collection<UUID> userIds);
}
