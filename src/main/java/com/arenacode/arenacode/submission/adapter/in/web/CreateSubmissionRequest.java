package com.arenacode.arenacode.submission.adapter.in.web;

import com.arenacode.arenacode.submission.domain.ProgrammingLanguage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Corpo de {@code POST /api/v1/submissions}. O problema é o da partida. */
public record CreateSubmissionRequest(
    @NotNull UUID matchId, @NotNull ProgrammingLanguage language, @NotBlank String sourceCode) {}
