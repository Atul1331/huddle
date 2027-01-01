package com.huddle.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddSongRequest(
        @NotNull(message = "Song is required.")
        UUID songId) {
}