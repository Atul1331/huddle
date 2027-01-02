package com.huddle.service;

import com.huddle.entity.Room;
import com.huddle.enums.RoomEventType;
import com.huddle.enums.UserType;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.RoomEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class GuestCleanupService {

    private static final Logger log = LoggerFactory.getLogger(GuestCleanupService.class);
    private static final Duration GRACE = Duration.ofHours(1);

    private final UserRepository users;
    private final RoomRepository rooms;
    private final RoomMemberRepository members;
    private final QueueEntryRepository entries;
    private final PlaybackService playback;
    private final RoomEvents events;

    public GuestCleanupService(UserRepository users, RoomRepository rooms, RoomMemberRepository members,
                               QueueEntryRepository entries, PlaybackService playback, RoomEvents events) {
        this.users = users;
        this.rooms = rooms;
        this.members = members;
        this.entries = entries;
        this.playback = playback;
        this.events = events;
    }

    @Scheduled(initialDelayString = "${huddle.guest-cleanup.initial-delay}",
            fixedDelayString = "${huddle.guest-cleanup.interval}")
    @Transactional
    public int removeExpiredGuests() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        List<UUID> expired = users.findIdsWithoutSessionAfter(UserType.GUEST, now.minus(GRACE));
        if (expired.isEmpty()) {
            return 0;
        }

        // Lock and close their rooms first, so nobody can join in between
        List<Room> hosted = rooms.findActiveByHostsForUpdate(expired);
        hosted.forEach(room -> events.publish(RoomEventType.ROOM_CLOSED, room.getId(), null,
                events.activeUserIds(room.getId())));
        hosted.forEach(room -> playback.endForClosedRoom(room.getId(), now));
        hosted.forEach(room -> room.close(now));
        hosted.forEach(room -> members.markAllLeft(room.getId(), now));
        hosted.forEach(room -> entries.removeAllQueued(room.getId()));

        // Closed rooms have no active members left, so these are the other rooms
        List<UUID> leftRooms = members.findRoomIdsWithActiveMembers(expired);
        members.anonymise(expired, now);
        leftRooms.forEach(roomId -> events.publish(RoomEventType.USER_LEFT, roomId, null));
        int removed = users.deleteByIds(expired);

        log.info("Guest cleanup removed {} users and closed {} rooms", removed, hosted.size());
        return removed;
    }
}