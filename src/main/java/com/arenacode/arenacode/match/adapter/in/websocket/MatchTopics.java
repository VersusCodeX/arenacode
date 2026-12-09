package com.arenacode.arenacode.match.adapter.in.websocket;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Destinos STOMP das partidas: {@code /topic/matches/{matchId}}. */
public final class MatchTopics {

  public static final String PREFIX = "/topic/matches/";
  private static final Pattern MATCH_TOPIC =
      Pattern.compile(
          "^/topic/matches/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
              + "[0-9a-fA-F]{12})$");

  private MatchTopics() {}

  public static String of(UUID matchId) {
    return PREFIX + matchId;
  }

  /** Partida do destino, ou vazio se o destino não é o tópico de uma partida. */
  static Optional<UUID> matchIdOf(String destination) {
    if (destination == null) {
      return Optional.empty();
    }
    Matcher matcher = MATCH_TOPIC.matcher(destination);
    return matcher.matches() ? Optional.of(UUID.fromString(matcher.group(1))) : Optional.empty();
  }
}
