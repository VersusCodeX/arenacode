package com.arenacode.arenacode.match.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Conteúdo de cada tipo de evento da partida. Nunca leva código-fonte nem dados de casos de teste:
 * o oponente e os espectadores recebem só o progresso agregado (RF08).
 */
public sealed interface MatchEventPayload {

  MatchEventType type();

  /** Um jogador entrou na sala (desafio aceito, RF08.3). */
  record PlayerJoined(UUID userId, PlayerSide side) implements MatchEventPayload {
    public PlayerJoined {
      Objects.requireNonNull(userId, "userId must not be null");
      Objects.requireNonNull(side, "side must not be null");
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.PLAYER_JOINED;
    }
  }

  /** Um jogador confirmou que está pronto. */
  record PlayerReady(UUID userId) implements MatchEventPayload {
    public PlayerReady {
      Objects.requireNonNull(userId, "userId must not be null");
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.PLAYER_READY;
    }
  }

  /** A partida iniciou: o problema é revelado e o tempo começa a correr. */
  record MatchStarted(UUID problemId, Instant startedAt, Instant endsAt)
      implements MatchEventPayload {
    public MatchStarted {
      Objects.requireNonNull(problemId, "problemId must not be null");
      Objects.requireNonNull(startedAt, "startedAt must not be null");
      Objects.requireNonNull(endsAt, "endsAt must not be null");
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.MATCH_STARTED;
    }
  }

  /**
   * Um jogador enviou código e ele aguarda avaliação (issue #41). Só diz quem submeteu; o horário
   * de envio é o {@code occurredAt} do evento.
   */
  record SubmissionReceived(UUID userId) implements MatchEventPayload {
    public SubmissionReceived {
      Objects.requireNonNull(userId, "userId must not be null");
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.SUBMISSION_RECEIVED;
    }
  }

  /**
   * Resultado de uma submissão, em forma agregada. Publicado quando o resultado do worker chega à
   * API (issue #40).
   *
   * @param verdict nome do veredicto da submissão
   * @param submittedAt horário em que o servidor recebeu a submissão, base dos desempates (RF03)
   */
  record SubmissionEvaluated(
      UUID userId, String verdict, int testsPassed, int testsTotal, Instant submittedAt)
      implements MatchEventPayload {
    public SubmissionEvaluated {
      Objects.requireNonNull(userId, "userId must not be null");
      Objects.requireNonNull(verdict, "verdict must not be null");
      Objects.requireNonNull(submittedAt, "submittedAt must not be null");
      if (testsTotal < 0 || testsPassed < 0 || testsPassed > testsTotal) {
        throw new IllegalArgumentException("testsPassed must be between 0 and testsTotal");
      }
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.SUBMISSION_EVALUATED;
    }
  }

  /** A partida terminou, com o resultado de cada jogador. */
  record MatchFinished(List<PlayerOutcome> players) implements MatchEventPayload {
    public MatchFinished {
      players = List.copyOf(players);
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.MATCH_FINISHED;
    }

    public record PlayerOutcome(UUID userId, MatchPlayerResult result) {}
  }

  /** A sala expirou sem iniciar. */
  record MatchExpired(Reason reason) implements MatchEventPayload {
    public MatchExpired {
      Objects.requireNonNull(reason, "reason must not be null");
    }

    @Override
    public MatchEventType type() {
      return MatchEventType.MATCH_EXPIRED;
    }

    public enum Reason {
      /** Nenhum oponente entrou a tempo. */
      NO_OPPONENT,
      /** A sala ficou completa, mas os dois não confirmaram a tempo. */
      NOT_READY
    }
  }
}
