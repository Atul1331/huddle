package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.PlaybackSessionRepository;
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
@SpringBootTest
@ActiveProfiles("test")
class PlaybackConcurrencyTest {

    @Autowired
    private PlaybackService playback;

    @Autowired
    private QueueService queue;

    @Autowired
    private RoomService roomService;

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

    private UUID songId;
    private UserResponse host;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        songId = songs.save(new Song("Concurrency test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        host = UserResponse.from(users.save(new User("Asha", UserType.GUEST, Instant.now())));
        room = roomService.create(host, new CreateRoomRequest(null, null));
    }

    @AfterEach
    void cleanUp() {
        // The room first; its queue entries and sessions go with it
        rooms.deleteById(room.id());
        songs.deleteById(songId);
        users.deleteById(host.id());
    }

    @RepeatedTest(5)
    void nextAndCompletionTogetherSkipOnlyOneSong() throws Exception {
        add();
        add();
        add();
        UUID session = sessions.findByRoomIdAndEndedAtIsNull(room.id()).orElseThrow().getId();

        List<String> errors = runTogether(List.of(
                () -> playback.next(host.id(), room.id(), session),
                () -> playback.complete(host.id(), room.id(), session)));

        assertEquals(List.of("STALE_PLAYBACK"), errors);
        assertEquals(1, queued());
    }

    @RepeatedTest(5)
    void simultaneousFirstAddsStartOnlyOneSong() throws Exception {
        assertEquals(List.of(), runTogether(Collections.nCopies(4, this::add)));

        assertTrue(sessions.findByRoomIdAndEndedAtIsNull(room.id()).isPresent());
        assertEquals(3, queued());
    }

    @RepeatedTest(5)
    void nothingKeepsPlayingInARoomThatCloses() throws Exception {
        add();
        add();
        UUID session = sessions.findByRoomIdAndEndedAtIsNull(room.id()).orElseThrow().getId();

        List<String> errors = runTogether(List.of(
                () -> playback.next(host.id(), room.id(), session),
                () -> roomService.close(host.id(), room.id())));

        // "next" is refused if it arrives second
        assertTrue(errors.stream().allMatch("ROOM_CLOSED"::equals));
        assertTrue(sessions.findByRoomIdAndEndedAtIsNull(room.id()).isEmpty());
    }

    private void add() {
        queue.add(host.id(), room.id(), songId);
    }

    private long queued() {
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