package com.huddle.service;

import com.huddle.entity.Room;
import com.huddle.enums.RoomEventType;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.websocket.RoomEvents;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
class RoomCloser {

    private final RoomMemberRepository members;
    private final QueueEntryRepository entries;
    private final PlaybackService playback;
    private final RoomEvents events;

    RoomCloser(RoomMemberRepository members, QueueEntryRepository entries,
               PlaybackService playback, RoomEvents events) {
        this.members = members;
        this.entries = entries;
        this.playback = playback;
        this.events = events;
    }

    /**
     * The caller must hold the room lock. This clears the persistence context,
     * so entities loaded earlier are detached afterwards.
     */
    void close(Room room, Instant now) {
        UUID roomId = room.getId();
        // Read before everyone is marked as left
        List<UUID> recipients = events.activeUserIds(roomId);
        room.close(now);
        playback.endForClosedRoom(roomId, now);
        events.publish(RoomEventType.ROOM_CLOSED, roomId, null, recipients);
        // Bulk updates last: they save the changes above, then clear the context
        members.markAllLeft(roomId, now);
        entries.removeAllQueued(roomId);
    }
}