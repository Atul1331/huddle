package com.huddle.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** The session the host is acting on, so a late or repeated call is refused. */
public record PlaybackCommandRequest(@NotNull UUID sessionId) {
}