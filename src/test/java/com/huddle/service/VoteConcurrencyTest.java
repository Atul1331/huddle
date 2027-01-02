package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.UserRepository;
import com.huddle.repository.VoteRepository;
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
@SpringBootTest(properties = "huddle.room.max-votes-per-user=2")
@ActiveProfiles("test")
class VoteConcurrencyTest {

    @Autowired
    private VoteService voting;

    @Autowired
    private QueueService queue;

    @Autowired
    private RoomService roomService;

    @Autowired
    private VoteRepository votes;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    private final List<UUID> createdRooms = new ArrayList<>();
    private final List<UUID> createdUsers = new ArrayList<>();
    private UUID songId;
    private UserResponse host;
    private UserResponse guest;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        songId = songs.save(new Song("Concurrency test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        host = newUser();
        guest = newUser();
        room = roomService.create(host, new CreateRoomRequest(null, null));
        createdRooms.add(room.id());
        roomService.join(guest, room.roomCode(), new JoinRoomRequest(null));
        queue.add(host.id(), room.id(), songId); // starts playing
    }

    @AfterEach
    void cleanUp() {
        // Rooms first; their memberships, queue entries and votes go with them
        rooms.deleteAllById(createdRooms);
        songs.deleteById(songId);
        users.deleteAllById(createdUsers);
    }

    @RepeatedTest(5)
    void simultaneousVotesNeverExceedTheLimit() throws Exception {
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID entryId = addEntry(i);
            tasks.add(() -> voting.vote(guest.id(), room.id(), entryId));
        }

        assertEquals(Collections.nCopies(3, "VOTE_LIMIT_REACHED"), runTogether(tasks));
        assertEquals(2, votes.countActive(room.id(), guest.id()));
    }

    @RepeatedTest(5)
    void simultaneousVotesForOneEntryStoreOneVote() throws Exception {
        UUID entryId = addEntry(0);

        List<Runnable> tasks = Collections.nCopies(6, () -> voting.vote(guest.id(), room.id(), entryId));

        assertEquals(List.of(), runTogether(tasks));
        assertEquals(1, votes.countActive(room.id(), guest.id()));
    }

    @RepeatedTest(5)
    void noVoteSurvivesLeaving() throws Exception {
        UUID entryId = addEntry(0);

        List<String> errors = runTogether(List.of(
                () -> voting.vote(guest.id(), room.id(), entryId),
                () -> roomService.leave(guest.id(), room.id())));

        // The vote is refused if it arrives second
        assertTrue(errors.stream().allMatch("NOT_ROOM_MEMBER"::equals));
        assertEquals(0, votes.countActive(room.id(), guest.id()));
    }

    @RepeatedTest(5)
    void votingOnAnEntryBeingRemovedIsSafe() throws Exception {
        UUID entryId = addEntry(0);

        List<String> errors = runTogether(List.of(
                () -> voting.vote(guest.id(), room.id(), entryId),
                () -> queue.remove(host.id(), room.id(), entryId)));

        assertTrue(errors.stream().allMatch("QUEUE_ENTRY_NOT_FOUND"::equals));
        assertEquals(0, votes.countActive(room.id(), guest.id()));
    }

    private UserResponse newUser() {
        User user = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        createdUsers.add(user.getId());
        return UserResponse.from(user);
    }

    private UUID addEntry(int index) {
        return queue.add(host.id(), room.id(), songId).get(index).entryId();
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