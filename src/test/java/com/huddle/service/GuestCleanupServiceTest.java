package com.huddle.service;

import com.huddle.entity.*;
import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.RoomStatus;
import com.huddle.enums.UserType;
import com.huddle.repository.*;
import com.huddle.security.SessionTokens;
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
@Transactional // every test is rolled back
class GuestCleanupServiceTest {

    @Autowired
    private GuestCleanupService cleanup;

    @Autowired
    private UserRepository users;

    @Autowired
    private AuthSessionRepository sessions;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private RoomMemberRepository members;

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private SongRepository songs;

    @Autowired
    private PlaybackSessionRepository playbackSessions;

    @Test
    void closingAnExpiredHostsRoomRemovesWaitingSongs() {
        UUID host = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID room = saveRoom("TESTGC", host);
        Song song = songs.save(new Song("Test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        entries.save(new QueueEntry(room, song, host, Instant.now()));

        cleanup.removeExpiredGuests();

        assertEquals(0, entries.countByRoomIdAndStatus(room, QueueStatus.QUEUED));
    }

    @Test
    void closesTheRoomOfAnExpiredHost() {
        UUID host = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID guest = saveUser(UserType.GUEST, Duration.ofHours(2));
        UUID room = saveRoom("TESTGA", host);
        UUID hostMember = saveMember(room, host);
        UUID guestMember = saveMember(room, guest);

        cleanup.removeExpiredGuests();

        assertEquals(RoomStatus.CLOSED, rooms.findById(room).orElseThrow().getStatus());
        RoomMember removed = members.findById(hostMember).orElseThrow();
        assertNull(removed.getUser());
        assertNull(removed.getDisplayName());
        assertNotNull(members.findById(guestMember).orElseThrow().getLeftAt());
    }

    @Test
    void anExpiredMemberDoesNotCloseTheRoom() {
        UUID host = saveUser(UserType.GUEST, Duration.ofHours(2));
        UUID guest = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID room = saveRoom("TESTGB", host);
        UUID hostMember = saveMember(room, host);
        UUID guestMember = saveMember(room, guest);

        cleanup.removeExpiredGuests();

        assertEquals(RoomStatus.ACTIVE, rooms.findById(room).orElseThrow().getStatus());
        assertNull(members.findById(hostMember).orElseThrow().getLeftAt());
        RoomMember removed = members.findById(guestMember).orElseThrow();
        assertNull(removed.getUser());
        assertNotNull(removed.getLeftAt());
    }

    private UUID saveRoom(String code, UUID hostId) {
        return rooms.save(new Room(code, "Party", hostId, 20, Instant.now())).getId();
    }

    private UUID saveMember(UUID roomId, UUID userId) {
        return members.save(new RoomMember(roomId, users.getReferenceById(userId), "Asha", Instant.now())).getId();
    }

    @Test
    void removesOnlyLongExpiredGuests() {
        UUID expired = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID justExpired = saveUser(UserType.GUEST, Duration.ofMinutes(-10));
        UUID active = saveUser(UserType.GUEST, Duration.ofHours(2));
        UUID registered = saveUser(UserType.REGISTERED, Duration.ofHours(-2));

        cleanup.removeExpiredGuests();

        assertFalse(users.existsById(expired));
        assertTrue(users.existsById(justExpired));
        assertTrue(users.existsById(active));
        assertTrue(users.existsById(registered));
    }

    @Test
    void closingAnExpiredHostsRoomEndsTheCurrentSong() {
        UUID host = saveUser(UserType.GUEST, Duration.ofHours(-2));
        UUID room = saveRoom("TESTGD", host);
        Song song = songs.save(new Song("Test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        QueueEntry entry = new QueueEntry(room, song, host, Instant.now());
        entry.play();
        entries.save(entry);
        UUID session = playbackSessions.save(new PlaybackSession(room, entry, Instant.now())).getId();

        cleanup.removeExpiredGuests();

        assertEquals(PlaybackEndReason.ROOM_CLOSED,
                playbackSessions.findById(session).orElseThrow().getEndReason());
    }

    private UUID saveUser(UserType type, Duration expiresIn) {
        Instant now = Instant.now();
        User user = users.save(new User("Asha", type, now));
        sessions.save(new AuthSession(user, SessionTokens.hash(SessionTokens.generate()), now, now.plus(expiresIn)));
        return user.getId();
    }
}