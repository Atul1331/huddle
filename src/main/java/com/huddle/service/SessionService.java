package com.huddle.service;

import com.huddle.entity.AuthSession;
import com.huddle.entity.User;
import com.huddle.repository.AuthSessionRepository;
import com.huddle.security.SessionTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class SessionService {

    private final AuthSessionRepository sessions;
    private final Duration ttl;

    public SessionService(AuthSessionRepository sessions, @Value("${huddle.session.ttl}") Duration ttl) {
        this.sessions = sessions;
        this.ttl = ttl;
    }

    /** The raw token exists only in this return value. */
    public record IssuedSession(String token, Instant expiresAt) {
    }

    @Transactional
    public IssuedSession issue(User user) {
        String token = SessionTokens.generate();
        // PostgreSQL keeps microseconds, so match it
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant expiresAt = now.plus(ttl);
        sessions.save(new AuthSession(user, SessionTokens.hash(token), now, expiresAt));
        return new IssuedSession(token, expiresAt);
    }
}