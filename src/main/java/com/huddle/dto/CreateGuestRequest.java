package com.huddle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateGuestRequest(
        @NotBlank(message = "Display name is required.")
        @Size(max = 30, message = "Display name must be at most 30 characters.")
        @Pattern(regexp = "\\P{Cc}*", message = "Display name contains invalid characters.")
        String displayName) {

    public CreateGuestRequest {
        // Trim before validation runs
        displayName = displayName == null ? null : displayName.strip();
    }
}