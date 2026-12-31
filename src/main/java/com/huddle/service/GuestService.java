package com.huddle.service;

import com.huddle.dto.GuestResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class GuestService {

    private final UserRepository users;
    private final SessionService sessionService;

    public GuestService(UserRepository users, SessionService sessionService) {
        this.users = users;
        this.sessionService = sessionService;
    }

    /** User and session are saved together, or not at all. */
    @Transactional
    public GuestResponse create(String displayName) {
        User user = users.save(new User(displayName, UserType.GUEST,
                Instant.now().truncatedTo(ChronoUnit.MICROS)));
        SessionService.IssuedSession session = sessionService.issue(user);
        return new GuestResponse(UserResponse.from(user), session.token(), session.expiresAt());
    }
}