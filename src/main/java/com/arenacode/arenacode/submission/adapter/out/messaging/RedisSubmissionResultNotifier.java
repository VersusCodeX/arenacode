package com.arenacode.arenacode.submission.adapter.out.messaging;

import com.arenacode.arenacode.submission.application.SubmissionEvaluated;
import com.arenacode.arenacode.submission.application.SubmissionResultNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Publica o aviso de resultado no Redis. Falha de entrega só é registrada (ver a porta). */
@Component
class RedisSubmissionResultNotifier implements SubmissionResultNotifier {

  private static final Logger log = LoggerFactory.getLogger(RedisSubmissionResultNotifier.class);

  private final StringRedisTemplate redis;
  private final JsonMapper jsonMapper;

  RedisSubmissionResultNotifier(StringRedisTemplate redis, JsonMapper jsonMapper) {
    this.redis = redis;
    this.jsonMapper = jsonMapper;
  }

  @Override
  public void notifyEvaluated(SubmissionEvaluated evaluated) {
    try {
      redis.convertAndSend(
          SubmissionEventsChannel.SUBMISSION_EVALUATED, jsonMapper.writeValueAsString(evaluated));
    } catch (RuntimeException e) {
      log.warn(
          "Could not publish the result of submission {}; reconciliation will settle the match",
          evaluated.submissionId(),
          e);
    }
  }
}
