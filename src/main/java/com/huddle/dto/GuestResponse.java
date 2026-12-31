package com.huddle.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/** token is present only when a new guest is created. */
public record GuestResponse(
        UserResponse user,
        @JsonInclude(JsonInclude.Include.NON_NULL) String token,
        Instant expiresAt) {
}