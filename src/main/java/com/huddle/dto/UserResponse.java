package com.huddle.dto;

import com.huddle.entity.User;
import com.huddle.enums.UserType;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String displayName, UserType userType, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getDisplayName(), user.getUserType(), user.getCreatedAt());
    }
}