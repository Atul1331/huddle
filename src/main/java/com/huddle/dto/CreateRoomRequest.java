package com.huddle.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Both fields are optional. */
public record CreateRoomRequest(
        @Size(max = 30, message = "Display name must be at most 30 characters.")
        @Pattern(regexp = "\\P{Cc}*", message = "Display name contains invalid characters.")
        String displayName,

        @Size(max = 50, message = "Room name must be at most 50 characters.")
        @Pattern(regexp = "\\P{Cc}*", message = "Room name contains invalid characters.")
        String name) {

    public CreateRoomRequest {
        // Trim before validation runs; blank means not given
        displayName = clean(displayName);
        name = clean(name);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}