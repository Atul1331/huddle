package com.huddle.repository;

import com.huddle.entity.Room;
import com.huddle.entity.RoomHistory;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // every test is rolled back
class RoomHistoryRepositoryTest {

    @Autowired
    private RoomHistoryRepository history;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private UserRepository users;

    @Autowired
    private EntityManager entityManager;

    private final Instant start = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Test
    void storesASummary() {
        UUID room = saveRoom("TESTHA");
        history.saveAndFlush(new RoomHistory(room, start, start.plusSeconds(90), 3, 2));
        entityManager.clear();

        RoomHistory stored = history.findById(room).orElseThrow();

        assertEquals(start, stored.getStartedAt());
        assertEquals(start.plusSeconds(90), stored.getEndedAt());
        assertEquals(3, stored.getUniqueParticipantCount());
        assertEquals(2, stored.getSongsPlayedCount());
        assertFalse(stored.isNew());
    }

    @Test
    void rejectsASecondSummaryForARoom() {
        UUID room = saveRoom("TESTHB");
        history.saveAndFlush(new RoomHistory(room, start, start, 1, 0));
        entityManager.clear();

        assertThrows(DataIntegrityViolationException.class,
                () -> history.saveAndFlush(new RoomHistory(room, start, start, 5, 5)));
    }

    @Test
    void rejectsASummaryForAnUnknownRoom() {
        assertThrows(DataIntegrityViolationException.class,
                () -> history.saveAndFlush(new RoomHistory(UUID.randomUUID(), start, start, 1, 0)));
    }

    @Test
    void rejectsANegativeCount() {
        UUID room = saveRoom("TESTHC");

        assertThrows(DataIntegrityViolationException.class,
                () -> history.saveAndFlush(new RoomHistory(room, start, start, 1, -1)));
    }

    @Test
    void rejectsAnEndBeforeTheStart() {
        UUID room = saveRoom("TESTHD");

        assertThrows(DataIntegrityViolationException.class,
                () -> history.saveAndFlush(new RoomHistory(room, start, start.minusSeconds(1), 1, 0)));
    }

    private UUID saveRoom(String code) {
        User host = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        return rooms.saveAndFlush(new Room(code, "Party", host.getId(), 20, Instant.now())).getId();
    }
}