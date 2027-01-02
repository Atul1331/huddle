package com.huddle.websocket;

import com.huddle.security.AuthenticatedUser;
import com.huddle.service.SessionService;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

import java.security.Principal;

/**
 * Checks every frame a client sends. Clients may connect with a valid session
 * and listen to their own event queue. Everything else is rejected.
 */
public class StompAuthInterceptor implements ChannelInterceptor {

    public static final String EVENTS_DESTINATION = "/user/queue/events";

    private static final String PREFIX = "Bearer ";

    private final SessionService sessionService;

    public StompAuthInterceptor(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            throw rejected("FORBIDDEN");
        }
        StompCommand command = accessor.getCommand();
        if (command == null) {
            return message; // heartbeat
        }
        switch (command) {
            case CONNECT, STOMP -> accessor.setUser(authenticate(accessor));
            case SUBSCRIBE -> requireOwnQueue(accessor);
            case UNSUBSCRIBE, DISCONNECT -> {
            }
            // Includes SEND: all commands go through the REST API
            default -> throw rejected("FORBIDDEN");
        }
        return message;
    }

    private Principal authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            throw rejected("UNAUTHENTICATED");
        }
        String userId = sessionService.authenticate(header.substring(PREFIX.length()).strip())
                .map(AuthenticatedUser::userId)
                .orElseThrow(() -> rejected("UNAUTHENTICATED"))
                .toString();
        // The principal's name is what events are addressed to
        return () -> userId;
    }

    // An exact match, because the broker accepts wildcards that would expose other users' queues
    private void requireOwnQueue(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null || !EVENTS_DESTINATION.equals(accessor.getDestination())) {
            throw rejected("FORBIDDEN");
        }
    }

    private static MessageDeliveryException rejected(String code) {
        return new MessageDeliveryException(code);
    }
}