package com.arenacode.arenacode.submission.domain;

/** Tentativa de mudar uma submissão de forma incompatível com o seu estado atual. */
public class InvalidSubmissionStateException extends IllegalStateException {

  public InvalidSubmissionStateException(SubmissionStatus current, String action) {
    super("Cannot " + action + " a submission in status " + current);
  }
}
