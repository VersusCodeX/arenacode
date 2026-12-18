package com.arenacode.arenacode.identity.adapter.out.persistence;

import com.arenacode.arenacode.identity.domain.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

  @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
  Optional<User> findByEmailIgnoreCase(@Param("email") String email);

  boolean existsByEmailIgnoreCase(String email);

  /** Só o id e o nome de exibição dos usuários, numa única consulta. */
  @Query("SELECT u.id AS id, u.displayName AS displayName FROM User u WHERE u.id IN :ids")
  List<DisplayNameView> findDisplayNames(@Param("ids") Collection<UUID> ids);

  /** Projeção de {@link #findDisplayNames}. */
  interface DisplayNameView {

    UUID getId();

    String getDisplayName();
  }
}
