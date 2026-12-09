package com.arenacode.arenacode.match.application;

import com.arenacode.arenacode.match.domain.MatchInvitation;
import java.util.Optional;
import java.util.UUID;

/** Port de saída para persistência de convites de sala privada. */
public interface MatchInvitationRepository {

  MatchInvitation save(MatchInvitation invitation);

  Optional<MatchInvitation> findByTokenHash(String tokenHash);

  Optional<MatchInvitation> findPendingByMatchId(UUID matchId);
}
