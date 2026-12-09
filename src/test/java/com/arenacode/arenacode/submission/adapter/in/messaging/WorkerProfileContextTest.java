package com.arenacode.arenacode.submission.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.arenacode.arenacode.submission.application.SubmissionResultNotifier;
import com.arenacode.arenacode.submission.application.SubmissionWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.WebApplicationContext;

/**
 * O processo worker (perfil {@code worker}, issue #40) sobe sem servidor web, sem WebSocket e sem
 * ouvir os avisos que ele mesmo publica. Os laços ficam desligados pelo perfil de testes.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles({"test", "worker"})
class WorkerProfileContextTest {

  @Autowired private ApplicationContext context;

  @Test
  void workerShouldStartWithoutTheApiSide() {
    assertThat(context).isNotInstanceOf(WebApplicationContext.class);
    assertThat(context.getEnvironment().getProperty("spring.main.web-application-type"))
        .isEqualTo("none");
    assertThat(context.getBeansOfType(SubmissionWorker.class)).hasSize(1);
    assertThat(context.getBeansOfType(SubmissionResultNotifier.class)).hasSize(1);
    assertThat(context.getBeanNamesForType(SimpMessagingTemplate.class)).isEmpty();
    assertThat(context.getBeanNamesForType(SubmissionEvaluatedListener.class)).isEmpty();
    assertThat(context.getBeanNamesForType(SubmissionWorkerRunner.class)).isEmpty();
  }
}
