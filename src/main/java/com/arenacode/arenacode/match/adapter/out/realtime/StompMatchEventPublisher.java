package com.arenacode.arenacode.match.adapter.out.realtime;

import com.arenacode.arenacode.match.adapter.in.websocket.MatchTopics;
import com.arenacode.arenacode.match.application.MatchEventsRecorded;
import com.arenacode.arenacode.match.domain.MatchEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Entrega os eventos da partida no tópico da sala, só depois do commit: nenhum cliente recebe uma
 * mudança que foi desfeita.
 *
 * <p>A entrega não é garantida (conexão caindo, por exemplo). O cliente detecta a lacuna pela
 * sequência e recupera o estado pelo snapshot ({@code GET /api/v1/matches/{id}}).
 */
@Component
@Profile("!worker")
class StompMatchEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(StompMatchEventPublisher.class);

  private final SimpMessagingTemplate messagingTemplate;

  StompMatchEventPublisher(SimpMessagingTemplate messagingTemplate) {
    this.messagingTemplate = messagingTemplate;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void publish(MatchEventsRecorded recorded) {
    String destination = MatchTopics.of(recorded.matchId());
    for (MatchEvent event : recorded.events()) {
      try {
        messagingTemplate.convertAndSend(destination, MatchEventMessage.from(event));
      } catch (MessagingException e) {
        log.warn(
            "Could not deliver event {} #{} of match {}",
            event.type(),
            event.sequence(),
            recorded.matchId(),
            e);
      }
    }
  }
}
