package com.huddle.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The display name is optional. */
public record JoinRoomRequest(
        @Size(max = 30, message = "Display name must be at most 30 characters.")
        @Pattern(regexp = "\\P{Cc}*", message = "Display name contains invalid characters.")
        String displayName) {

    public JoinRoomRequest {
        // Trim before validation runs; blank means not given
        displayName = displayName == null || displayName.isBlank() ? null : displayName.strip();
    }
}