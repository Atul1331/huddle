package com.huddle.dto;

import com.huddle.enums.RoomEventType;

import java.time.Instant;
import java.util.UUID;

/** Says that something changed; clients reload the room. userId is the affected member, if any. */
public record RoomEventResponse(RoomEventType type, UUID roomId, UUID userId, Instant occurredAt) {
}