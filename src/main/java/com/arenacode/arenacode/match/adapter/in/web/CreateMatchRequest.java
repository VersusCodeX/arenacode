package com.arenacode.arenacode.match.adapter.in.web;

import jakarta.validation.constraints.NotNull;

/** Corpo de {@code POST /api/v1/matches}. */
public record CreateMatchRequest(
    @NotNull(message = "visibility is required") RoomVisibility visibility) {

  /** Visibilidades aceitas na criação de sala (RF03.1). */
  public enum RoomVisibility {
    PUBLIC,
    PRIVATE
  }
}
