package com.huddle.websocket;

import com.huddle.dto.RoomEventResponse;
import com.huddle.enums.RoomEventType;
import com.huddle.repository.RoomMemberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Call publish inside the transaction that makes the change.
 * Nothing is sent unless that transaction commits.
 */
@Component
public class RoomEvents {

    public record Notification(Set<UUID> recipients, RoomEventResponse event) {
    }

    private final RoomMemberRepository members;
    private final ApplicationEventPublisher publisher;
    private final SimpMessagingTemplate messaging;

    public RoomEvents(RoomMemberRepository members, ApplicationEventPublisher publisher,
                      SimpMessagingTemplate messaging) {
        this.members = members;
        this.publisher = publisher;
        this.messaging = messaging;
    }

    public List<UUID> activeUserIds(UUID roomId) {
        return members.findActiveUserIds(roomId);
    }

    /** To the active members, and to the affected user even if they are no longer one. */
    public void publish(RoomEventType type, UUID roomId, UUID userId) {
        publish(type, roomId, userId, activeUserIds(roomId));
    }

    public void publish(RoomEventType type, UUID roomId, UUID userId, Collection<UUID> recipients) {
        Set<UUID> all = new HashSet<>(recipients);
        if (userId != null) {
            all.add(userId);
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        publisher.publishEvent(new Notification(all, new RoomEventResponse(type, roomId, userId, now)));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(Notification notification) {
        notification.recipients().forEach(recipient -> messaging.convertAndSendToUser(
                recipient.toString(), "/queue/events", notification.event()));
    }
}