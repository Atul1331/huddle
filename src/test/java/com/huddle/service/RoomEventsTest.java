package com.huddle.service;

import com.huddle.dto.*;
import com.huddle.entity.User;
import com.huddle.enums.RoomEventType;
import com.huddle.enums.UserType;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.RoomEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@RecordApplicationEvents
class RoomEventsTest {

    @Autowired
    private RoomService roomService;

    @Autowired
    private UserRepository users;

    @Autowired
    private ApplicationEvents recorded;

    private UserResponse host;
    private UserResponse ravi;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        host = newUser("Asha");
        ravi = newUser("Ravi");
        room = roomService.create(host, new CreateRoomRequest(null, null));
        join(ravi);
    }

    @Test
    void aRepeatedJoinSendsNothing() {
        join(ravi);

        assertEquals(1, sent().size());
        assertLast(RoomEventType.USER_JOINED, Set.of(host, ravi));
    }

    @Test
    void aRemovedMemberIsToldOnceAndThenExcluded() {
        UserResponse meena = newUser("Meena");
        join(meena);

        roomService.removeMember(host.id(), room.id(), ravi.id());
        assertLast(RoomEventType.USER_REMOVED, Set.of(host, ravi, meena));

        roomService.transferHost(host.id(), room.id(), meena.id());
        assertLast(RoomEventType.HOST_CHANGED, Set.of(host, meena));
    }

    @Test
    void leavingTellsTheOthers() {
        roomService.leave(ravi.id(), room.id());

        assertLast(RoomEventType.USER_LEFT, Set.of(host, ravi));
    }

    @Test
    void closingTellsEveryoneWhoWasThere() {
        roomService.close(host.id(), room.id());

        assertLast(RoomEventType.ROOM_CLOSED, Set.of(host, ravi));
    }

    private UserResponse newUser(String name) {
        return UserResponse.from(users.save(new User(name, UserType.GUEST, Instant.now())));
    }

    private void join(UserResponse user) {
        roomService.join(user, room.roomCode(), new JoinRoomRequest(null));
    }

    private List<RoomEvents.Notification> sent() {
        return recorded.stream(RoomEvents.Notification.class).toList();
    }

    private void assertLast(RoomEventType type, Set<UserResponse> recipients) {
        RoomEvents.Notification last = sent().getLast();
        assertEquals(type, last.event().type());
        assertEquals(recipients.stream().map(UserResponse::id).collect(java.util.stream.Collectors.toSet()),
                last.recipients());
    }
}