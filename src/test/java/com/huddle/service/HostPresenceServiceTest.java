package com.huddle.service;

import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.entity.User;
import com.huddle.enums.RoomEventType;
import com.huddle.enums.UserType;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.PresenceRegistry;
import com.huddle.websocket.RoomEvents;
import org.junit.jupiter.api.AfterEach;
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

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
@Transactional // every test is rolled back
class HostPresenceServiceTest {

    @Autowired
    private HostPresenceService hostPresence;
    @Autowired
    private PresenceRegistry registry;
    @Autowired
    private UserRepository users;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private RoomMemberRepository members;
    @Autowired
    private ApplicationEvents recorded;

    private User host;
    private Room room;

    @BeforeEach
    void setUp() {
        host = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        room = rooms.save(new Room("TESTHP", "Presence", host.getId(), 20, Instant.now()));
        members.save(new RoomMember(room.getId(), host, "Asha", Instant.now()));
    }

    @AfterEach
    void forgetSession() {
        registry.disconnected("s1"); // the registry is not rolled back
    }

    @Test
    void marksAnAbsentHostOnlyOnce() {
        hostPresence.sync(host.getId());
        Instant first = room.getHostDisconnectedAt();
        hostPresence.sync(host.getId());

        assertNotNull(first);
        assertEquals(first, room.getHostDisconnectedAt());
        assertEquals(List.of(RoomEventType.HOST_DISCONNECTED), eventTypes());
    }

    @Test
    void clearsTheMarkWhenTheHostReturns() {
        hostPresence.sync(host.getId());

        registry.connected(host.getId(), "s1");
        hostPresence.sync(host.getId());

        assertNull(room.getHostDisconnectedAt());
        assertEquals(List.of(RoomEventType.HOST_DISCONNECTED, RoomEventType.HOST_RECONNECTED), eventTypes());
    }

    @Test
    void aConnectedHostCausesNoEvent() {
        registry.connected(host.getId(), "s1");

        hostPresence.sync(host.getId());

        assertNull(room.getHostDisconnectedAt());
        assertEquals(List.of(), eventTypes());
    }

    private List<RoomEventType> eventTypes() {
        return recorded.stream(RoomEvents.Notification.class)
                .map(notification -> notification.event().type())
                .toList();
    }
}