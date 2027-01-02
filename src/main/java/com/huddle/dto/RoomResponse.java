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
        Instant hostDisconnectedAt,
        int maxQueueCapacity,
        int maxVotesPerUser,
        Instant createdAt,
        List<MemberResponse> members,
        PlaybackResponse playback,
        List<QueueItemResponse> queue) {

    public static RoomResponse from(Room room, List<RoomMember> activeMembers, PlaybackResponse playback,
                                    List<QueueItemResponse> queue, int maxVotesPerUser) {
        return new RoomResponse(room.getId(), room.getRoomCode(), room.getName(), room.getStatus(),
                room.getHostUserId(), room.getHostDisconnectedAt(), room.getMaxQueueCapacity(), maxVotesPerUser,
                room.getCreatedAt(),
                activeMembers.stream().map(MemberResponse::from).toList(),
                playback,
                queue);
    }
}