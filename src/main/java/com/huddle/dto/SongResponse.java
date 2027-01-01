package com.huddle.dto;

import java.util.UUID;

public record SongResponse(
        UUID id,
        String title,
        String artist,
        String album,
        int durationSeconds,
        String artworkUrl,
        String audioUrl) {
}