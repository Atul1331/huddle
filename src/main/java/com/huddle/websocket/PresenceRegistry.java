package com.huddle.websocket;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Open WebSocket sessions per user. In memory, so for a single application instance only. */
@Component
public class PresenceRegistry {

    private final Map<String, UUID> userBySession = new HashMap<>();
    private final Map<UUID, Set<String>> sessionsByUser = new HashMap<>();

    public synchronized void connected(UUID userId, String sessionId) {
        userBySession.put(sessionId, userId);
        sessionsByUser.computeIfAbsent(userId, id -> new HashSet<>()).add(sessionId);
    }

    /** The user of the session, or empty if the session is unknown. Safe to repeat. */
    public synchronized Optional<UUID> disconnected(String sessionId) {
        UUID userId = userBySession.remove(sessionId);
        if (userId == null) {
            return Optional.empty();
        }
        Set<String> sessions = sessionsByUser.get(userId);
        sessions.remove(sessionId);
        if (sessions.isEmpty()) {
            sessionsByUser.remove(userId);
        }
        return Optional.of(userId);
    }

    public synchronized boolean isConnected(UUID userId) {
        return sessionsByUser.containsKey(userId);
    }
}