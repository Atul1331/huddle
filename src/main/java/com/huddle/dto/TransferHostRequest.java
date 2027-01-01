package com.huddle.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record TransferHostRequest(
        @NotNull(message = "User is required.")
        UUID userId) {
}