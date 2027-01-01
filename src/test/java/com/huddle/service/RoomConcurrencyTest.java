package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Room;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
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
class RoomConcurrencyTest {

    @Autowired
    private RoomService service;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private RoomMemberRepository members;

    @Autowired
    private UserRepository users;

    private final List<UUID> createdRooms = new ArrayList<>();
    private final List<UUID> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        // Rooms first; their memberships go with them
        rooms.deleteAllById(createdRooms);
        users.deleteAllById(createdUsers);
    }

    @Test
    void joiningManyTimesAtOnceGivesOneMembership() throws Exception {
        RoomResponse room = createRoom(newUser());
        UserResponse guest = newUser();

        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> join(guest, room));
        }

        assertEquals(List.of(), runTogether(tasks));
        assertEquals(2, activeMembers(room));
    }

    @RepeatedTest(5)
    void nobodyStaysInARoomThatCloses() throws Exception {
        UserResponse host = newUser();
        RoomResponse room = createRoom(host);

        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UserResponse guest = newUser();
            tasks.add(() -> join(guest, room));
        }
        tasks.add(() -> service.close(host.id(), room.id()));

        // Joins that arrive after the close are refused
        assertTrue(runTogether(tasks).stream().allMatch("ROOM_CLOSED"::equals));
        assertTrue(rooms.findById(room.id()).orElseThrow().isClosed());
        assertEquals(0, activeMembers(room));
    }

    @RepeatedTest(5)
    void theHostIsAlwaysAnActiveMember() throws Exception {
        UserResponse host = newUser();
        UserResponse guest = newUser();
        RoomResponse room = createRoom(host);
        join(guest, room);

        List<String> errors = runTogether(List.of(
                () -> service.transferHost(host.id(), room.id(), guest.id()),
                () -> service.leave(guest.id(), room.id())));

        // Whichever runs second is refused
        assertEquals(1, errors.size());
        assertTrue(List.of("HOST_CANNOT_LEAVE", "MEMBER_NOT_FOUND").contains(errors.get(0)));
        Room saved = rooms.findById(room.id()).orElseThrow();
        assertTrue(members.findByRoomIdAndUserId(room.id(), saved.getHostUserId()).orElseThrow().isActive());
    }

    private UserResponse newUser() {
        User user = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        createdUsers.add(user.getId());
        return UserResponse.from(user);
    }

    private RoomResponse createRoom(UserResponse host) {
        RoomResponse room = service.create(host, new CreateRoomRequest(null, null));
        createdRooms.add(room.id());
        return room;
    }

    private void join(UserResponse user, RoomResponse room) {
        service.join(user, room.roomCode(), new JoinRoomRequest(null));
    }

    private int activeMembers(RoomResponse room) {
        return members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.id()).size();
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