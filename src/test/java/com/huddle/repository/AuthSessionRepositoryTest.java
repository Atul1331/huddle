package com.huddle.repository;

import com.huddle.entity.AuthSession;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class AuthSessionRepositoryTest {

    // Random per run, so it cannot clash with rows already in the test database
    private final String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    private UserRepository users;

    @Autowired
    private AuthSessionRepository sessions;

    @Autowired
    private EntityManager entityManager;

    @Test
    void findsASessionAndItsUserByTokenHash() {
        User user = saveGuest();
        sessions.save(new AuthSession(user, hash, now, now.plus(5, ChronoUnit.HOURS)));
        flushAndClear();

        AuthSession found = sessions.findByTokenHash(hash).orElseThrow();

        assertEquals(user.getId(), found.getUser().getId());
        assertEquals("Asha", found.getUser().getDisplayName());
        assertEquals(now.plus(5, ChronoUnit.HOURS), found.getExpiresAt());
    }

    @Test
    void rejectsADuplicateTokenHash() {
        User user = saveGuest();
        sessions.saveAndFlush(new AuthSession(user, hash, now, now));

        assertThrows(DataIntegrityViolationException.class,
                () -> sessions.saveAndFlush(new AuthSession(user, hash, now, now)));
    }

    @Test
    void deletingAUserDeletesTheirSessions() {
        User user = saveGuest();
        sessions.save(new AuthSession(user, hash, now, now));
        flushAndClear();

        users.deleteById(user.getId());
        flushAndClear();

        assertTrue(sessions.findByTokenHash(hash).isEmpty());
    }

    private User saveGuest() {
        return users.save(new User("Asha", UserType.GUEST, now));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}