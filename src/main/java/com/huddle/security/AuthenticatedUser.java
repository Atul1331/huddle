package com.huddle.security;

import com.huddle.dto.UserResponse;

import java.time.Instant;
import java.util.UUID;

/** The logged-in user for one request. Services should receive userId() from here. */
public record AuthenticatedUser(UserResponse user, Instant sessionExpiresAt) {

    public UUID userId() {
        return user.id();
    }
}