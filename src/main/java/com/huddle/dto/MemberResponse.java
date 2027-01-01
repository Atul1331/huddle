package com.huddle.dto;

import com.huddle.entity.RoomMember;

import java.time.Instant;
import java.util.UUID;

public record MemberResponse(UUID userId, String displayName, Instant joinedAt) {

    public static MemberResponse from(RoomMember member) {
        return new MemberResponse(member.getUser().getId(), member.getDisplayName(), member.getJoinedAt());
    }
}