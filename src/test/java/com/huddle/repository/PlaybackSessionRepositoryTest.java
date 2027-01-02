package com.huddle.repository;

import com.huddle.entity.PlaybackSession;
import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class PlaybackSessionRepositoryTest {

    @Autowired
    private PlaybackSessionRepository sessions;

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    @Test
    void aRoomCannotHaveTwoOpenSessions() {
        Room room = saveRoom("TESTPA");
        save(room, saveEntry(room));
        QueueEntry second = saveEntry(room);

        assertThrows(DataIntegrityViolationException.class, () -> save(room, second));
    }

    @Test
    void endingASessionLetsTheNextOneStart() {
        Room room = saveRoom("TESTPB");
        QueueEntry first = saveEntry(room);
        PlaybackSession session = save(room, first);

        session.end(PlaybackEndReason.COMPLETED, Instant.now());
        sessions.flush();
        PlaybackSession next = save(room, saveEntry(room));

        assertEquals(QueueStatus.PLAYED, first.getStatus());
        assertEquals(next.getId(), sessions.findByRoomIdAndEndedAtIsNull(room.getId()).orElseThrow().getId());
    }

    @Test
    void thePositionStaysWithinTheSong() {
        Room room = saveRoom("TESTPC");
        PlaybackSession session = save(room, saveEntry(room));

        session.moveTo(500, Instant.now());
        assertEquals(100, session.getPositionSeconds());

        session.moveTo(-10, Instant.now());
        assertEquals(0, session.getPositionSeconds());
    }

    private Room saveRoom(String code) {
        User host = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        return rooms.saveAndFlush(new Room(code, "Party", host.getId(), 20, Instant.now()));
    }

    private QueueEntry saveEntry(Room room) {
        Song song = songs.save(new Song("Test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
        return entries.saveAndFlush(new QueueEntry(room.getId(), song, room.getHostUserId(), Instant.now()));
    }

    private PlaybackSession save(Room room, QueueEntry entry) {
        entry.play();
        return sessions.saveAndFlush(new PlaybackSession(room.getId(), entry, Instant.now()));
    }
}