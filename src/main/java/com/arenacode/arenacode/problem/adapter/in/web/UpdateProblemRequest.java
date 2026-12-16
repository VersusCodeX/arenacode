package com.arenacode.arenacode.problem.adapter.in.web;

import com.arenacode.arenacode.problem.application.ProblemAdminService.ProblemChanges;
import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Novo estado do problema (issue #25): substitui todos os campos editáveis. O slug não muda.
 *
 * @param version {@code version} lida no último {@code GET}; se o problema mudou depois, {@code
 *     409}
 */
public record UpdateProblemRequest(
    @NotBlank @Size(max = Problem.MAX_TITLE_LENGTH) String title,
    @NotBlank String statement,
    String inputSpecification,
    String outputSpecification,
    String constraintsDescription,
    @NotNull Difficulty difficulty,
    @NotNull Integer timeLimitMs,
    @NotNull Integer memoryLimitKb,
    @Size(max = ProblemRequests.MAX_TAGS)
        List<@NotBlank @Size(max = Tag.MAX_NAME_LENGTH) String> tags,
    @NotNull Long version) {

  public UpdateProblemRequest {
    // Item nulo na lista vira 400 na leitura do corpo.
    tags = tags == null ? null : List.copyOf(tags);
  }

  ProblemChanges toChanges() {
    return new ProblemChanges(
        title,
        statement,
        inputSpecification,
        outputSpecification,
        constraintsDescription,
        difficulty,
        timeLimitMs,
        memoryLimitKb,
        tags,
        version);
  }
}
