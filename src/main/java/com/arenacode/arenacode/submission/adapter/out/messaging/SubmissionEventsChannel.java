package com.arenacode.arenacode.submission.adapter.out.messaging;

/**
 * Canal Redis dos avisos de resultado de submissão (ADR 0006). Cada mensagem é um {@link
 * com.arenacode.arenacode.submission.application.SubmissionEvaluated} em JSON. Pub/sub não guarda
 * mensagem: quem não está ouvindo perde o aviso, e a reconciliação de partidas cobre a perda.
 */
public final class SubmissionEventsChannel {

  public static final String SUBMISSION_EVALUATED = "arenacode:submission-evaluated";

  private SubmissionEventsChannel() {}
}
