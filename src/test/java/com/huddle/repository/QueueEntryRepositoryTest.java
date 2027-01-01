package com.huddle.repository;

import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class QueueEntryRepositoryTest {

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    @Autowired
    private EntityManager entityManager;

    @Test
    void theSameSongCanBeQueuedTwice() {
        User host = saveUser();
        Room room = saveRoom("TESTQA", host.getId());
        Song song = saveSong();

        saveEntry(room, song, host);
        saveEntry(room, song, host);

        assertEquals(2, entries.countByRoomIdAndStatus(room.getId(), QueueStatus.QUEUED));
    }

    @Test
    void findsAnEntryOnlyInItsOwnRoom() {
        User host = saveUser();
        Room room = saveRoom("TESTQB", host.getId());
        Room other = saveRoom("TESTQC", host.getId());
        QueueEntry entry = saveEntry(room, saveSong(), host);

        assertTrue(entries.findByIdAndRoomId(entry.getId(), room.getId()).isPresent());
        assertTrue(entries.findByIdAndRoomId(entry.getId(), other.getId()).isEmpty());
    }

    @Test
    void removesAllQueuedEntriesOfOneRoomOnly() {
        User host = saveUser();
        Room room = saveRoom("TESTQD", host.getId());
        Room other = saveRoom("TESTQE", host.getId());
        Song song = saveSong();
        QueueEntry entry = saveEntry(room, song, host);
        saveEntry(other, song, host);

        entries.removeAllQueued(room.getId());

        assertEquals(QueueStatus.REMOVED, entries.findById(entry.getId()).orElseThrow().getStatus());
        assertEquals(1, entries.countByRoomIdAndStatus(other.getId(), QueueStatus.QUEUED));
    }

    @Test
    void deletingAUserKeepsTheirEntry() {
        User host = saveUser();
        User adder = saveUser();
        Room room = saveRoom("TESTQF", host.getId());
        QueueEntry entry = saveEntry(room, saveSong(), adder);
        entityManager.clear();

        users.deleteById(adder.getId());
        entityManager.flush();
        entityManager.clear();

        QueueEntry saved = entries.findById(entry.getId()).orElseThrow();
        assertNull(saved.getAddedByUserId());
        assertTrue(saved.isQueued());
    }

    private User saveUser() {
        return users.save(new User("Asha", UserType.GUEST, Instant.now()));
    }

    private Room saveRoom(String code, UUID hostUserId) {
        return rooms.saveAndFlush(new Room(code, "Party", hostUserId, 20, Instant.now()));
    }

    private Song saveSong() {
        return songs.save(new Song("Test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true));
    }

    private QueueEntry saveEntry(Room room, Song song, User adder) {
        return entries.saveAndFlush(new QueueEntry(room.getId(), song, adder.getId(), Instant.now()));
    }
}