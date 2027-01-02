package com.huddle.websocket;

import com.huddle.service.HostPresenceService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.util.UUID;

@Component
public class PresenceListener {

    private final PresenceRegistry registry;
    private final HostPresenceService hostPresence;

    public PresenceListener(PresenceRegistry registry, HostPresenceService hostPresence) {
        this.registry = registry;
        this.hostPresence = hostPresence;
    }

    /** Published only for connections that passed authentication. */
    @EventListener
    public void onConnect(SessionConnectEvent event) {
        Principal user = event.getUser();
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (user == null || sessionId == null) {
            return;
        }
        UUID userId = UUID.fromString(user.getName());
        registry.connected(userId, sessionId);
        hostPresence.sync(userId);
    }

    /** Can be published more than once for one session. */
    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        registry.disconnected(event.getSessionId()).ifPresent(hostPresence::sync);
    }
}