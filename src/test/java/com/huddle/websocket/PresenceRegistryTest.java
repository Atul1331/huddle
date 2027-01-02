package com.huddle.websocket;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PresenceRegistryTest {

    private final PresenceRegistry registry = new PresenceRegistry();
    private final UUID user = UUID.randomUUID();

    @Test
    void staysConnectedUntilTheLastSessionEnds() {
        registry.connected(user, "a");
        registry.connected(user, "b");

        registry.disconnected("a");
        assertTrue(registry.isConnected(user));

        registry.disconnected("b");
        assertFalse(registry.isConnected(user));
    }

    @Test
    void ignoresRepeatedAndUnknownDisconnects() {
        registry.connected(user, "a");

        assertEquals(Optional.of(user), registry.disconnected("a"));
        assertEquals(Optional.empty(), registry.disconnected("a"));
        assertEquals(Optional.empty(), registry.disconnected("never-connected"));
    }
}