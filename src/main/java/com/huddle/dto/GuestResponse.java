package com.huddle.dto;

import java.time.Instant;

public record GuestResponse(UserResponse user, String token, Instant expiresAt) {
}