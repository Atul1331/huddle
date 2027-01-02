package com.huddle.websocket;

import com.huddle.dto.*;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.UserType;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.UserRepository;
import com.huddle.service.PlaybackService;
import com.huddle.service.QueueService;
import com.huddle.service.RoomService;
import com.huddle.service.SessionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// Not @Transactional: events are only sent after a real commit
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RealTimeRoomTest {

    private static final String READY = "ready";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private UserRepository users;
    @Autowired
    private RoomRepository rooms;
    @Autowired
    private SongRepository songs;
    @Autowired
    private SessionService sessionService;
    @Autowired
    private RoomService roomService;
    @Autowired
    private QueueService queue;
    @Autowired
    private PlaybackService playback;
    @Autowired
    private SimpMessagingTemplate messaging;

    private final WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
    private final List<UUID> createdUsers = new ArrayList<>();
    private final List<StompSession> openSessions = new ArrayList<>();

    private UUID songId;
    private Member host;
    private Member ravi;
    private Member meena;
    private RoomResponse room;

    private record Member(UserResponse user, String token) {
        UUID id() {
            return user.id();
        }
    }

    private record Listener(StompSession session, BlockingQueue<String> inbox) {
    }

    @BeforeEach
    void setUp() {
        songId = songs.save(new Song("Real-time test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
        host = newMember("Asha");
        ravi = newMember("Ravi");
        meena = newMember("Meena");
        room = roomService.create(host.user(), new CreateRoomRequest(null, null));
        roomService.join(ravi.user(), room.roomCode(), new JoinRoomRequest(null));
        roomService.join(meena.user(), room.roomCode(), new JoinRoomRequest(null));
    }

    @AfterEach
    void cleanUp() {
        openSessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
        // The room first; its members, entries, votes and playback go with it
        if (room != null) {
            rooms.deleteById(room.id());
        }
        songs.deleteById(songId);
        users.deleteAllById(createdUsers);
    }

    @Test
    void everyMemberHearsSimultaneousAdds() throws Exception {
        add(host); // starts playing
        List<Listener> listeners = List.of(listen(host), listen(ravi), listen(meena));

        assertEquals(List.of(), runTogether(List.of(() -> add(host), () -> add(ravi), () -> add(meena))));

        for (Listener listener : listeners) {
            assertEquals(Collections.nCopies(3, "SONG_ADDED"), types(listener, 3));
            assertQuiet(listener);
        }
        assertEquals(3, queue.get(host.id(), room.id()).size());
    }

    @Test
    void racingCompletionsAnnounceOneAdvance() throws Exception {
        add(host);
        add(host);
        UUID session = playback.get(host.id(), room.id()).current().sessionId();
        Listener listener = listen(ravi);

        Runnable complete = () -> playback.complete(host.id(), room.id(), session);

        assertEquals(List.of("STALE_PLAYBACK"), runTogether(List.of(complete, complete)));
        assertEquals(List.of("SONG_COMPLETED", "SONG_STARTED"),
                types(listener, 2).stream().sorted().toList());
        assertQuiet(listener);
    }

    @Test
    void aReconnectingMemberReadsTheCurrentState() throws Exception {
        listen(ravi).session().disconnect();
        add(host);

        Listener again = listen(ravi);

        assertQuiet(again); // missed events are not replayed
        assertEquals("PLAYING", roomService.get(ravi.id(), room.roomCode()).playback().status());
        add(host);
        assertEquals(List.of("SONG_ADDED"), types(again, 1));
    }

    @Test
    void aRemovedMemberHearsNothingMore() throws Exception {
        add(host);
        Listener hostEvents = listen(host);
        Listener raviEvents = listen(ravi);

        roomService.removeMember(host.id(), room.id(), ravi.id());
        assertEquals(List.of("USER_REMOVED"), types(raviEvents, 1));
        assertEquals(List.of("USER_REMOVED"), types(hostEvents, 1));

        add(host);
        assertEquals(List.of("SONG_ADDED"), types(hostEvents, 1));
        assertQuiet(raviEvents);
    }

    private Member newMember(String name) {
        User user = users.save(new User(name, UserType.GUEST, Instant.now()));
        createdUsers.add(user.getId());
        return new Member(UserResponse.from(user), sessionService.issue(user).token());
    }

    private void add(Member member) {
        queue.add(member.id(), room.id(), songId);
    }

    /** Connects, subscribes, and waits until the subscription is active. */
    private Listener listen(Member member) throws Exception {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + member.token());
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(), headers, new StompSessionHandlerAdapter() {
                }).get(5, TimeUnit.SECONDS);
        openSessions.add(session);

        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        session.subscribe(StompAuthInterceptor.EVENTS_DESTINATION, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders stompHeaders) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders stompHeaders, Object payload) {
                inbox.add(new String((byte[]) payload, StandardCharsets.UTF_8));
            }
        });

        for (int attempt = 0; attempt < 50; attempt++) {
            messaging.convertAndSendToUser(member.id().toString(), "/queue/events", READY);
            if (inbox.poll(100, TimeUnit.MILLISECONDS) != null) {
                return new Listener(session, inbox);
            }
        }
        return fail("The subscription did not become active");
    }

    /** The types of the next events. Their order is not guaranteed. */
    private List<String> types(Listener listener, int count) throws InterruptedException {
        List<String> types = new ArrayList<>();
        while (types.size() < count) {
            String event = listener.inbox().poll(5, TimeUnit.SECONDS);
            assertNotNull(event, "Expected " + count + " events, got " + types);
            if (!event.equals(READY)) {
                types.add(JsonPath.read(event, "$.type"));
            }
        }
        return types;
    }

    private void assertQuiet(Listener listener) throws InterruptedException {
        String event;
        while ((event = listener.inbox().poll(500, TimeUnit.MILLISECONDS)) != null) {
            assertEquals(READY, event);
        }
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