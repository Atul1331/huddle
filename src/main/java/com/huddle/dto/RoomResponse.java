package com.huddle.dto;

import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.enums.RoomStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RoomResponse(
        UUID id,
        String roomCode,
        String name,
        RoomStatus status,
        UUID hostUserId,
        int maxQueueCapacity,
        Instant createdAt,
        List<MemberResponse> members) {

    public static RoomResponse from(Room room, List<RoomMember> activeMembers) {
        return new RoomResponse(room.getId(), room.getRoomCode(), room.getName(), room.getStatus(),
                room.getHostUserId(), room.getMaxQueueCapacity(), room.getCreatedAt(),
                activeMembers.stream().map(MemberResponse::from).toList());
    }
}