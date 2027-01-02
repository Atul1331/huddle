package com.huddle.service;

import com.huddle.entity.Room;
import com.huddle.enums.RoomEventType;
import com.huddle.repository.RoomRepository;
import com.huddle.websocket.PresenceRegistry;
import com.huddle.websocket.RoomEvents;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class HostPresenceService {

    private final RoomRepository rooms;
    private final PresenceRegistry presence;
    private final RoomEvents events;
    private final PlaybackService playback;

    public HostPresenceService(RoomRepository rooms, PresenceRegistry presence, PlaybackService playback,
                               RoomEvents events) {
        this.rooms = rooms;
        this.presence = presence;
        this.playback = playback;
        this.events = events;
    }

    /** Brings the rooms this user hosts in line with whether they are connected. */
    @Transactional
    public void sync(UUID userId) {
        List<Room> hosted = rooms.findActiveByHostsForUpdate(List.of(userId));
        // Read after locking, so a quick disconnect and reconnect cannot be applied out of order
        boolean connected = presence.isConnected(userId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        for (Room room : hosted) {
            if (connected) {
                if (room.markHostReconnected()) {
                    events.publish(RoomEventType.HOST_RECONNECTED, room.getId(), userId);
                    // Starts anything added while they were away
                    playback.startNextIfIdle(room);
                }
            } else if (room.markHostDisconnected(now)) {
                events.publish(RoomEventType.HOST_DISCONNECTED, room.getId(), userId);
                playback.pauseForAbsentHost(room.getId(), now);
            }
        }
    }
}