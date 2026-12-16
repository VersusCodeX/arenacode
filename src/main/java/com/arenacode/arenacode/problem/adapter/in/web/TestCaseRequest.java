package com.arenacode.arenacode.problem.adapter.in.web;

import com.arenacode.arenacode.problem.application.ProblemAdminService.TestCaseContent;
import com.arenacode.arenacode.problem.domain.TestCaseVisibility;
import jakarta.validation.constraints.NotNull;

/**
 * Caso de teste (issue #25). {@code PUBLIC} vira exemplo para o jogador; {@code PRIVATE} só é usado
 * no julgamento.
 *
 * @param weight padrão 1
 * @param enabled só na alteração; ausente, mantém como está. Na criação, o caso nasce habilitado
 */
public record TestCaseRequest(
    @NotNull String input,
    @NotNull String expectedOutput,
    @NotNull TestCaseVisibility visibility,
    Integer weight,
    Boolean enabled) {

  TestCaseContent toContent() {
    return new TestCaseContent(input, expectedOutput, visibility, weight, enabled);
  }
}
