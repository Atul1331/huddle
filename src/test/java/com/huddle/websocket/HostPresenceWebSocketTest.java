package com.huddle.websocket;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import com.huddle.service.RoomService;
import com.huddle.service.SessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.time.Instant;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class HostPresenceWebSocketTest {

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private UserRepository users;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private RoomService roomService;
    @Autowired
    private SessionService sessionService;

    private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
    private User user;
    private RoomResponse room;
    private StompSession session;

    @AfterEach
    void cleanUp() {
        if (session != null && session.isConnected()) {
            session.disconnect();
        }
        if (room != null) {
            rooms.deleteById(room.id());
        }
        if (user != null) {
            users.deleteById(user.getId());
        }
    }

    @Test
    void recordsTheHostLeavingAndReturning() throws Exception {
        user = users.save(new User("Asha", UserType.GUEST, Instant.now()));
        String token = sessionService.issue(user).token();
        room = roomService.create(UserResponse.from(user), new CreateRoomRequest(null, null));

        session = connect(token);
        session.disconnect();
        await(() -> disconnectedAt() != null);

        session = connect(token);
        await(() -> disconnectedAt() == null);
    }

    private Instant disconnectedAt() {
        return rooms.findById(room.id()).orElseThrow().getHostDisconnectedAt();
    }

    private StompSession connect(String token) throws Exception {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                new StompSessionHandlerAdapter() {
                }).get(5, TimeUnit.SECONDS);
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, "Timed out");
            Thread.sleep(100);
        }
    }
}