package com.arenacode.arenacode.match.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Uma passada do relógio das partidas: expira salas paradas, para as partidas ativas já resolvidas
 * por uma solução aceita (reconciliação do ADR 0006), encerra o tempo das demais e decide o
 * resultado das que estão em {@code FINISHING}. Cada partida é tratada na sua própria transação; a
 * falha de uma não impede as demais, que voltam na próxima passada.
 *
 * <p>Os passos vão nessa ordem para que uma partida cujo tempo acabou e que não tem submissões
 * pendentes, ou que já foi resolvida, termine na mesma passada.
 */
@Component
public class MatchSweeper {

  private static final Logger log = LoggerFactory.getLogger(MatchSweeper.class);

  private final MatchRepository matchRepository;
  private final MatchLifecycleService lifecycleService;
  private final MatchProperties properties;
  private final Clock clock;

  public MatchSweeper(
      MatchRepository matchRepository,
      MatchLifecycleService lifecycleService,
      MatchProperties properties,
      Clock clock) {
    this.matchRepository = matchRepository;
    this.lifecycleService = lifecycleService;
    this.properties = properties;
    this.clock = clock;
  }

  public void sweep() {
    Instant now = clock.instant();
    int limit = properties.scheduler().batchSize();
    apply(
        "expire",
        matchRepository.findIdsToExpire(
            now.minus(properties.waitingTimeout()), now.minus(properties.readyTimeout()), limit),
        lifecycleService::expireIfStale);
    apply("stop", matchRepository.findActiveIds(limit), lifecycleService::stopIfSolved);
    apply(
        "close", matchRepository.findActiveIdsEndedBy(now, limit), lifecycleService::closeIfTimeUp);
    apply("finish", matchRepository.findFinishingIds(limit), lifecycleService::finishIfSettled);
  }

  private static void apply(String step, List<UUID> matchIds, Consumer<UUID> action) {
    for (UUID matchId : matchIds) {
      try {
        action.accept(matchId);
      } catch (RuntimeException e) {
        log.warn("Match sweep step '{}' failed for match {}", step, matchId, e);
      }
    }
  }
}
