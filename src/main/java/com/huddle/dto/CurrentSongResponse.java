package com.huddle.dto;

import java.time.Instant;
import java.util.UUID;

public record CurrentSongResponse(
        UUID sessionId,
        UUID entryId,
        SongResponse song,
        AddedByResponse addedBy,
        int positionSeconds,
        Instant positionUpdatedAt,
        Instant startedAt) {
}