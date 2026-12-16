package com.arenacode.arenacode.problem.adapter.in.web;

import com.arenacode.arenacode.problem.application.ProblemAdminService.ProblemDraft;
import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Problema novo (issue #25). Limites ausentes ficam com o padrão: 2000 ms e 262144 KB.
 *
 * @param slug identificador estável em kebab-case minúsculo; não muda depois
 * @param tags nomes das tags; as que não existem são criadas
 */
public record CreateProblemRequest(
    @NotBlank
        @Size(max = Problem.MAX_SLUG_LENGTH)
        @Pattern(
            regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
            message = "slug must be lowercase kebab-case (a-z, 0-9, '-')")
        String slug,
    @NotBlank @Size(max = Problem.MAX_TITLE_LENGTH) String title,
    @NotBlank String statement,
    String inputSpecification,
    String outputSpecification,
    String constraintsDescription,
    @NotNull Difficulty difficulty,
    Integer timeLimitMs,
    Integer memoryLimitKb,
    @Size(max = ProblemRequests.MAX_TAGS)
        List<@NotBlank @Size(max = Tag.MAX_NAME_LENGTH) String> tags) {

  public CreateProblemRequest {
    // Item nulo na lista vira 400 na leitura do corpo.
    tags = tags == null ? null : List.copyOf(tags);
  }

  ProblemDraft toDraft() {
    return new ProblemDraft(
        slug,
        title,
        statement,
        inputSpecification,
        outputSpecification,
        constraintsDescription,
        difficulty,
        timeLimitMs,
        memoryLimitKb,
        tags);
  }
}
