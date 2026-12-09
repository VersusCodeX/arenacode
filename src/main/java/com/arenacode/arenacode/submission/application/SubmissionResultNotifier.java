package com.arenacode.arenacode.submission.application;

/**
 * Avisa a API de que uma submissão foi avaliada (Redis pub/sub, ADR 0006). O aviso é só um atalho:
 * se ele se perder, a reconciliação de partidas chega ao mesmo estado pelo banco. Por isso a
 * implementação não lança exceção por falha de entrega.
 */
public interface SubmissionResultNotifier {

  void notifyEvaluated(SubmissionEvaluated evaluated);
}
