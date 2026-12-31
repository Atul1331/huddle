package com.huddle.service;

import com.huddle.entity.AuthSession;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.repository.AuthSessionRepository;
import com.huddle.repository.UserRepository;
import com.huddle.security.SessionTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class GuestCleanupServiceTest {

    @Autowired
    private GuestCleanupService cleanup;

    @Autowired
    private UserRepository users;

    @Autowired
    private AuthSessionRepository sessions;

    @Test
    void removesOnlyLongExpiredGuests() {
        UUID expired = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID justExpired = saveUser(UserType.GUEST, Duration.ofMinutes(-10));
        UUID active = saveUser(UserType.GUEST, Duration.ofHours(2));
        UUID registered = saveUser(UserType.REGISTERED, Duration.ofHours(-2));

        cleanup.removeExpiredGuests();

        assertFalse(users.existsById(expired));
        assertTrue(users.existsById(justExpired));
        assertTrue(users.existsById(active));
        assertTrue(users.existsById(registered));
    }

    private UUID saveUser(UserType type, Duration expiresIn) {
        Instant now = Instant.now();
        User user = users.save(new User("Asha", type, now));
        sessions.save(new AuthSession(user, SessionTokens.hash(SessionTokens.generate()), now, now.plus(expiresIn)));
        return user.getId();
    }
}