package com.huddle.dto;

import java.util.UUID;

/** Both fields are null once the guest who added the song has been deleted. */
public record AddedByResponse(UUID userId, String displayName) {
}