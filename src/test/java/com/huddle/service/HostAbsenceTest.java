package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.PlaybackSession;
import com.huddle.entity.Room;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.PlaybackStatus;
import com.huddle.enums.UserType;
import com.huddle.repository.PlaybackSessionRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.PresenceRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class HostAbsenceTest {

    @Autowired
    private HostPresenceService hostPresence;
    @Autowired
    private PresenceRegistry registry;
    @Autowired
    private RoomService roomService;
    @Autowired
    private QueueService queue;
    @Autowired
    private PlaybackService playback;
    @Autowired
    private PlaybackSessionRepository sessions;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private SongRepository songs;
    @Autowired
    private UserRepository users;

    private final List<String> connections = new ArrayList<>();
    private UserResponse host;
    private UserResponse ravi;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        host = newUser("Asha");
        ravi = newUser("Ravi");
        room = roomService.create(host, new CreateRoomRequest(null, null));
        roomService.join(ravi, room.roomCode(), new JoinRoomRequest(null));
    }

    @AfterEach
    void forgetConnections() {
        connections.forEach(registry::disconnected); // the registry is not rolled back
    }

    @Test
    void theSongPausesWhenTheHostLeavesAndStaysPausedOnReturn() {
        addSong();

        hostPresence.sync(host.id());
        assertEquals(PlaybackStatus.PAUSED, current().orElseThrow().getStatus());

        connect(host);
        hostPresence.sync(host.id());
        assertEquals(PlaybackStatus.PAUSED, current().orElseThrow().getStatus());
    }

    @Test
    void aSongAddedWhileTheHostIsAwayStartsWhenTheyReturn() {
        hostPresence.sync(host.id());

        addSong();
        assertTrue(current().isEmpty());
        assertEquals(1, queue.get(ravi.id(), room.id()).size());

        connect(host);
        hostPresence.sync(host.id());
        assertEquals(PlaybackStatus.PLAYING, current().orElseThrow().getStatus());
        assertTrue(queue.get(ravi.id(), room.id()).isEmpty());
    }

    @Test
    void aHostStillSendingCommandsCanAdvance() {
        addSong();
        addSong();
        UUID first = current().orElseThrow().getId();
        hostPresence.sync(host.id());

        playback.next(host.id(), room.id(), first);

        assertNotEquals(first, current().orElseThrow().getId());
    }

    @Test
    void transferringToAConnectedMemberClearsTheTimerAndStartsTheQueue() {
        hostPresence.sync(host.id());
        addSong();
        connect(ravi);

        roomService.transferHost(host.id(), room.id(), ravi.id());

        assertNull(storedRoom().getHostDisconnectedAt());
        assertEquals(PlaybackStatus.PLAYING, current().orElseThrow().getStatus());
    }

    @Test
    void transferringToAnOfflineMemberStartsNothing() {
        hostPresence.sync(host.id());
        addSong();

        roomService.transferHost(host.id(), room.id(), ravi.id());

        assertNull(storedRoom().getHostDisconnectedAt());
        assertTrue(current().isEmpty());
    }

    private UserResponse newUser(String name) {
        return UserResponse.from(users.save(new User(name, UserType.GUEST, Instant.now())));
    }

    private void connect(UserResponse user) {
        String sessionId = UUID.randomUUID().toString();
        connections.add(sessionId);
        registry.connected(user.id(), sessionId);
    }

    private void addSong() {
        Song song = songs.save(new Song("Absence test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        queue.add(ravi.id(), room.id(), song.getId());
    }

    private Optional<PlaybackSession> current() {
        return sessions.findByRoomIdAndEndedAtIsNull(room.id());
    }

    private Room storedRoom() {
        return rooms.findById(room.id()).orElseThrow();
    }
}