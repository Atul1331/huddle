package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Room;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import com.huddle.repository.*;
import com.huddle.websocket.PresenceRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class HostClosureTest {

    @Autowired
    private HostPresenceJob job;
    @Autowired
    private PresenceRegistry registry;
    @Autowired
    private RoomService roomService;
    @Autowired
    private QueueService queue;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private RoomMemberRepository members;
    @Autowired
    private QueueEntryRepository entries;
    @Autowired
    private PlaybackSessionRepository sessions;
    @Autowired
    private SongRepository songs;
    @Autowired
    private UserRepository users;

    private final String connection = UUID.randomUUID().toString();
    private UserResponse host;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        host = UserResponse.from(users.save(new User("Asha", UserType.GUEST, Instant.now())));
        room = roomService.create(host, new CreateRoomRequest(null, null));
    }

    @AfterEach
    void forgetConnection() {
        registry.disconnected(connection); // the registry is not rolled back
    }

    @Test
    void closesARoomWhoseHostDidNotReturn() {
        addSong();
        addSong();
        UUID session = sessions.findByRoomIdAndEndedAtIsNull(room.id()).orElseThrow().getId();
        awayFor(Duration.ofMinutes(6));

        job.sweep();

        assertTrue(stored().isClosed());
        assertTrue(members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.id()).isEmpty());
        assertEquals(0, entries.countByRoomIdAndStatus(room.id(), QueueStatus.QUEUED));
        assertEquals(PlaybackEndReason.ROOM_CLOSED, sessions.findById(session).orElseThrow().getEndReason());
    }

    @Test
    void keepsTheRoomDuringTheGracePeriod() {
        awayFor(Duration.ofMinutes(4));

        job.sweep();

        assertFalse(stored().isClosed());
    }

    @Test
    void aConnectedHostKeepsTheRoomAndLosesTheTimer() {
        awayFor(Duration.ofMinutes(6));
        registry.connected(host.id(), connection);

        job.sweep();

        assertFalse(stored().isClosed());
        assertNull(stored().getHostDisconnectedAt());
    }

    @Test
    void startsATimerForAHostWhoNeverConnected() {
        job.sweep();

        assertNotNull(stored().getHostDisconnectedAt());
        assertFalse(stored().isClosed());
    }

    @Test
    void restartingGivesAFullGracePeriod() {
        awayFor(Duration.ofMinutes(6));

        job.restartTimers();
        job.sweep();

        assertFalse(stored().isClosed());
    }

    private void awayFor(Duration duration) {
        stored().markHostDisconnected(Instant.now().minus(duration));
    }

    private Room stored() {
        return rooms.findById(room.id()).orElseThrow();
    }

    private void addSong() {
        Song song = songs.save(new Song("Closure test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        queue.add(host.id(), room.id(), song.getId());
    }
}