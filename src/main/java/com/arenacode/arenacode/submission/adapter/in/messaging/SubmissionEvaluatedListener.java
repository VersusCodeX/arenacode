package com.arenacode.arenacode.submission.adapter.in.messaging;

import com.arenacode.arenacode.match.application.MatchLifecycleService;
import com.arenacode.arenacode.submission.adapter.out.messaging.SubmissionEventsChannel;
import com.arenacode.arenacode.submission.application.SubmissionEvaluated;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Na API, ouve os avisos do worker e leva o resultado à partida: registra o evento {@code
 * SUBMISSION_EVALUATED}, para a partida na primeira solução aceita e a encerra se nada mais estiver
 * pendente. Tudo isso também acontece, com atraso, pela reconciliação de partidas, que cobre avisos
 * perdidos; só o evento de progresso depende deste aviso.
 */
@Component
@Profile("!worker")
class SubmissionEvaluatedListener implements MessageListener {

  private static final Logger log = LoggerFactory.getLogger(SubmissionEvaluatedListener.class);

  private final MatchLifecycleService lifecycleService;
  private final JsonMapper jsonMapper;

  SubmissionEvaluatedListener(
      MatchLifecycleService lifecycleService,
      JsonMapper jsonMapper,
      RedisMessageListenerContainer listenerContainer) {
    this.lifecycleService = lifecycleService;
    this.jsonMapper = jsonMapper;
    // Container padrão do Spring Boot (redisMessageListenerContainer).
    listenerContainer.addMessageListener(
        this, new ChannelTopic(SubmissionEventsChannel.SUBMISSION_EVALUATED));
  }

  @Override
  public void onMessage(Message message, byte[] pattern) {
    SubmissionEvaluated evaluated;
    try {
      evaluated =
          jsonMapper.readValue(
              new String(message.getBody(), StandardCharsets.UTF_8), SubmissionEvaluated.class);
    } catch (JacksonException | IllegalArgumentException e) {
      log.warn("Ignoring malformed submission event", e);
      return;
    }
    handle(evaluated);
  }

  void handle(SubmissionEvaluated evaluated) {
    try {
      lifecycleService.onSubmissionEvaluated(
          evaluated.matchId(),
          evaluated.userId(),
          evaluated.status().name(),
          evaluated.testsPassed(),
          evaluated.testsTotal(),
          evaluated.submittedAt(),
          evaluated.accepted());
      lifecycleService.finishIfSettled(evaluated.matchId());
    } catch (RuntimeException e) {
      log.warn(
          "Could not apply the result of submission {} to match {}",
          evaluated.submissionId(),
          evaluated.matchId(),
          e);
    }
  }
}
