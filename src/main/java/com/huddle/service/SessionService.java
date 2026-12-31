package com.huddle.service;

import com.huddle.dto.UserResponse;
import com.huddle.entity.AuthSession;
import com.huddle.entity.User;
import com.huddle.repository.AuthSessionRepository;
import com.huddle.security.AuthenticatedUser;
import com.huddle.security.SessionTokens;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
public class SessionService {

    // Extend at most this often, to avoid a database write on every request
    private static final Duration RENEW_INTERVAL = Duration.ofMinutes(5);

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
        Instant now = now();
        Instant expiresAt = now.plus(ttl);
        sessions.save(new AuthSession(user, SessionTokens.hash(token), now, expiresAt));
        return new IssuedSession(token, expiresAt);
    }

    /** Empty if the token is unknown or expired. Use extends the session. */
    @Transactional
    public Optional<AuthenticatedUser> authenticate(String token) {
        Instant now = now();
        return sessions.findByTokenHash(SessionTokens.hash(token))
                .filter(session -> !session.isExpired(now))
                .map(session -> {
                    Instant renewed = now.plus(ttl);
                    if (Duration.between(session.getExpiresAt(), renewed).compareTo(RENEW_INTERVAL) >= 0) {
                        session.extendTo(renewed);
                    }
                    return new AuthenticatedUser(UserResponse.from(session.getUser()), session.getExpiresAt());
                });
    }

    // PostgreSQL keeps microseconds, so match it
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}