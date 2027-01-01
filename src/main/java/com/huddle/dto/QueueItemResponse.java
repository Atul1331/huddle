package com.huddle.dto;

import java.time.Instant;
import java.util.UUID;

/** Position starts at 1: the next song to play. votedByMe is about the user who asked. */
public record QueueItemResponse(
        UUID entryId,
        int position,
        int voteCount,
        boolean votedByMe,
        Instant addedAt,
        AddedByResponse addedBy,
        SongResponse song) {
}