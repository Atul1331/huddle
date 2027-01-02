package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Room;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.PresenceRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

// Not @Transactional: each thread needs its own committed transaction
@SpringBootTest
@ActiveProfiles("test")
class HostClosureConcurrencyTest {

    @Autowired
    private HostPresenceService hostPresence;
    @Autowired
    private PresenceRegistry registry;
    @Autowired
    private RoomService roomService;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private RoomMemberRepository members;
    @Autowired
    private UserRepository users;

    private final String connection = UUID.randomUUID().toString();
    private UserResponse host;
    private RoomResponse room;
    private Instant cutoff;

    @BeforeEach
    void setUp() {
        host = UserResponse.from(users.save(new User("Asha", UserType.GUEST, Instant.now())));
        room = roomService.create(host, new CreateRoomRequest(null, null));
        Room away = stored();
        away.markHostDisconnected(Instant.now().minus(Duration.ofMinutes(6)));
        rooms.save(away);
        cutoff = Instant.now().minus(Duration.ofMinutes(5));
    }

    @AfterEach
    void cleanUp() {
        registry.disconnected(connection);
        rooms.deleteById(room.id());
        users.deleteById(host.id());
    }

    @RepeatedTest(5)
    void aReturningHostNeverLeavesAHalfClosedRoom() throws Exception {
        runTogether(
                () -> {
                    registry.connected(host.id(), connection);
                    hostPresence.sync(host.id());
                },
                () -> hostPresence.closeIfExpired(room.id(), cutoff));

        Room saved = stored();
        int active = members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.id()).size();
        if (saved.isClosed()) {
            assertEquals(0, active);
        } else {
            assertEquals(1, active);
            assertNull(saved.getHostDisconnectedAt());
        }
    }

    @RepeatedTest(5)
    void manualCloseAndExpiryCloseTheRoomOnce() throws Exception {
        runTogether(
                () -> {
                    try {
                        roomService.close(host.id(), room.id());
                    } catch (ApiException ex) {
                        assertEquals("ROOM_CLOSED", ex.getCode());
                    }
                },
                () -> hostPresence.closeIfExpired(room.id(), cutoff));

        assertTrue(stored().isClosed());
    }

    private Room stored() {
        return rooms.findById(room.id()).orElseThrow();
    }

    private void runTogether(Runnable... tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.length)) {
            List<Future<Void>> results = new ArrayList<>();
            for (Runnable task : tasks) {
                Callable<Void> waitThenRun = () -> {
                    start.await();
                    task.run();
                    return null;
                };
                results.add(pool.submit(waitThenRun));
            }
            start.countDown();
            for (Future<Void> result : results) {
                result.get(60, TimeUnit.SECONDS);
            }
        }
    }
}