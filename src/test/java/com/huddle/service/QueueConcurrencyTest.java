package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// Not @Transactional: each thread needs its own committed transaction
@SpringBootTest(properties = "huddle.room.max-queue-capacity=3")
@ActiveProfiles("test")
class QueueConcurrencyTest {

    @Autowired
    private QueueService queue;

    @Autowired
    private RoomService roomService;

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    private final List<UUID> createdRooms = new ArrayList<>();
    private final List<UUID> createdUsers = new ArrayList<>();
    private UUID songId;

    @BeforeEach
    void setUp() {
        songId = songs.save(new Song("Concurrency test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
    }

    @AfterEach
    void cleanUp() {
        // Rooms first; their memberships and queue entries go with them
        rooms.deleteAllById(createdRooms);
        songs.deleteById(songId);
        users.deleteAllById(createdUsers);
    }

    @RepeatedTest(5)
    void simultaneousAddsNeverExceedTheCapacity() throws Exception {
        UserResponse host = newUser();
        RoomResponse room = createRoom(host);

        List<Runnable> tasks = Collections.nCopies(8, () -> queue.add(host.id(), room.id(), songId));

        assertEquals(Collections.nCopies(5, "QUEUE_FULL"), runTogether(tasks));
        assertEquals(3, queued(room));
    }

    @RepeatedTest(5)
    void nothingStaysQueuedInARoomThatCloses() throws Exception {
        UserResponse host = newUser();
        RoomResponse room = createRoom(host);

        List<Runnable> tasks = new ArrayList<>(
                Collections.nCopies(3, () -> queue.add(host.id(), room.id(), songId)));
        tasks.add(() -> roomService.close(host.id(), room.id()));

        // Adds that arrive after the close are refused
        assertTrue(runTogether(tasks).stream().allMatch("ROOM_CLOSED"::equals));
        assertEquals(0, queued(room));
    }

    @RepeatedTest(5)
    void anEntryIsRemovedOnlyOnce() throws Exception {
        UserResponse host = newUser();
        UserResponse guest = newUser();
        RoomResponse room = createRoom(host);
        roomService.join(guest, room.roomCode(), new JoinRoomRequest(null));
        UUID entryId = queue.add(guest.id(), room.id(), songId).get(0).entryId();

        List<String> errors = runTogether(List.of(
                () -> queue.remove(host.id(), room.id(), entryId),
                () -> queue.remove(guest.id(), room.id(), entryId)));

        assertEquals(List.of("QUEUE_ENTRY_NOT_FOUND"), errors);
    }

    private UserResponse newUser() {
        User user = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        createdUsers.add(user.getId());
        return UserResponse.from(user);
    }

    private RoomResponse createRoom(UserResponse host) {
        RoomResponse room = roomService.create(host, new CreateRoomRequest(null, null));
        createdRooms.add(room.id());
        queue.add(host.id(), room.id(), songId); // starts playing
        return room;
    }

    private long queued(RoomResponse room) {
        return entries.countByRoomIdAndStatus(room.id(), QueueStatus.QUEUED);
    }

    /** Starts all tasks at once and returns the codes of the refused ones. */
    private List<String> runTogether(List<Runnable> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<String> errors = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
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
                try {
                    result.get(60, TimeUnit.SECONDS);
                } catch (ExecutionException ex) {
                    if (ex.getCause() instanceof ApiException refused) {
                        errors.add(refused.getCode());
                    } else {
                        throw ex;
                    }
                }
            }
        }
        return errors;
    }
}