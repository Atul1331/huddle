package com.huddle.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record PlaybackPositionRequest(
        @NotNull UUID sessionId,
        @NotNull @PositiveOrZero Integer positionSeconds) {
}