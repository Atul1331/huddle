package com.huddle.dto;

import java.time.Instant;
import java.util.UUID;

/** Position starts at 1: the next song to play. */
public record QueueItemResponse(
        UUID entryId,
        int position,
        int voteCount,
        Instant addedAt,
        AddedByResponse addedBy,
        SongResponse song) {
}