package com.huddle.websocket;

import com.huddle.entity.User;
import com.huddle.enums.RoomEventType;
import com.huddle.enums.UserType;
import com.huddle.repository.UserRepository;
import com.huddle.service.SessionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// A real server, because MockMvc cannot open a WebSocket
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketConnectionTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private UserRepository users;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private SimpMessagingTemplate messaging;

    @Autowired
    private RoomEvents roomEvents;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
    private final List<UUID> createdUsers = new ArrayList<>();
    private final List<StompSession> openSessions = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        openSessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
        createdUsers.forEach(users::deleteById);
    }

    @Test
    void eachUserReceivesOnlyTheirOwnEvents() throws Exception {
        Guest asha = guest("Asha");
        Guest ravi = guest("Ravi");
        BlockingQueue<String> ashaEvents = listen(connect(asha.token(), new Errors()));
        BlockingQueue<String> raviEvents = listen(connect(ravi.token(), new Errors()));

        // Makes sure Ravi's subscription is active before checking what he does not get
        assertEquals("for-ravi", sendUntilReceived(ravi, "for-ravi", raviEvents));
        assertEquals("for-asha", sendUntilReceived(asha, "for-asha", ashaEvents));

        String extra;
        while ((extra = raviEvents.poll(500, TimeUnit.MILLISECONDS)) != null) {
            assertEquals("for-ravi", extra);
        }
    }

    @Test
    void rejectsAMissingOrUnknownToken() throws Exception {
        for (String token : new String[]{null, "not-a-token"}) {
            Errors errors = new Errors();
            start(token, new WebSocketHttpHeaders(), errors);
            assertEquals("UNAUTHENTICATED", errors.next());
        }
    }

    @Test
    void rejectsAWildcardSubscription() throws Exception {
        Errors errors = new Errors();
        StompSession session = connect(guest("Asha").token(), errors);

        session.subscribe("/queue/**", new Collector(new LinkedBlockingQueue<>()));

        assertEquals("FORBIDDEN", errors.next());
    }

    @Test
    void rejectsMessagesFromClients() throws Exception {
        Errors errors = new Errors();
        StompSession session = connect(guest("Asha").token(), errors);

        session.send("/queue/events", "hello".getBytes(StandardCharsets.UTF_8));

        assertEquals("FORBIDDEN", errors.next());
    }

    @Test
    void rejectsAnUnknownOrigin() {
        WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
        handshake.setOrigin("http://evil.example");

        CompletableFuture<StompSession> attempt = start(null, handshake, new Errors());

        assertThrows(ExecutionException.class, () -> attempt.get(5, TimeUnit.SECONDS));
    }

    @Test
    void eventsAreSentOnlyAfterACommit() throws Exception {
        Guest asha = guest("Asha");
        BlockingQueue<String> events = listen(connect(asha.token(), new Errors()));
        assertNotNull(sendUntilReceived(asha, "ready", events));
        while (events.poll(500, TimeUnit.MILLISECONDS) != null) {
            // drain the extra "ready" messages
        }
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        UUID roomId = UUID.randomUUID();

        transaction.executeWithoutResult(status -> {
            roomEvents.publish(RoomEventType.SONG_ADDED, roomId, null, List.of(asha.id()));
            status.setRollbackOnly();
        });
        assertNull(events.poll(500, TimeUnit.MILLISECONDS));

        transaction.executeWithoutResult(status ->
                roomEvents.publish(RoomEventType.SONG_STARTED, roomId, null, List.of(asha.id())));
        String event = events.poll(5, TimeUnit.SECONDS);
        assertNotNull(event);
        assertEquals("SONG_STARTED", JsonPath.read(event, "$.type"));
        assertEquals(roomId.toString(), JsonPath.read(event, "$.roomId"));
    }

    private record Guest(UUID id, String token) {
    }

    private Guest guest(String name) {
        User user = users.save(new User(name, UserType.GUEST, Instant.now()));
        createdUsers.add(user.getId());
        return new Guest(user.getId(), sessionService.issue(user).token());
    }

    private CompletableFuture<StompSession> start(String token, WebSocketHttpHeaders handshake, Errors errors) {
        StompHeaders headers = new StompHeaders();
        if (token != null) {
            headers.add("Authorization", "Bearer " + token);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws", handshake, headers, errors);
    }

    private StompSession connect(String token, Errors errors) throws Exception {
        StompSession session = start(token, new WebSocketHttpHeaders(), errors).get(5, TimeUnit.SECONDS);
        openSessions.add(session);
        return session;
    }

    private BlockingQueue<String> listen(StompSession session) {
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        session.subscribe(StompAuthInterceptor.EVENTS_DESTINATION, new Collector(received));
        return received;
    }

    // Subscribing is asynchronous, so the first messages can be missed
    private String sendUntilReceived(Guest guest, String text, BlockingQueue<String> received) throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            messaging.convertAndSendToUser(guest.id().toString(), "/queue/events", text);
            String event = received.poll(100, TimeUnit.MILLISECONDS);
            if (event != null) {
                return event;
            }
        }
        return null;
    }

    private static class Collector implements StompFrameHandler {

        private final BlockingQueue<String> received;

        private Collector(BlockingQueue<String> received) {
            this.received = received;
        }

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            received.add(new String((byte[]) payload, StandardCharsets.UTF_8));
        }
    }

    /** Collects the ERROR frames the server sends. */
    private static class Errors extends StompSessionHandlerAdapter {

        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            messages.add(String.valueOf(headers.getFirst("message")));
        }

        private String next() throws InterruptedException {
            return messages.poll(5, TimeUnit.SECONDS);
        }
    }
}