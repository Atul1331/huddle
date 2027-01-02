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
import com.huddle.entity.Song;
import com.huddle.exception.ApiException;
import com.huddle.repository.SongRepository;

import java.util.UUID;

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

    @Autowired
    private QueueService queue;

    @Autowired
    private VoteService voting;

    @Autowired
    private SongRepository songs;

    @Autowired
    private PlaybackService playback;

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

    @Test
    void queueAndVoteChangesAreAnnouncedOnce() {
        UUID song = newSong();
        queue.add(ravi.id(), room.id(), song); // starts playing
        UUID waiting = queue.add(ravi.id(), room.id(), song).getFirst().entryId();

        voting.vote(ravi.id(), room.id(), waiting);
        voting.vote(ravi.id(), room.id(), waiting);
        voting.unvote(ravi.id(), room.id(), waiting);
        voting.unvote(ravi.id(), room.id(), waiting);
        queue.remove(host.id(), room.id(), waiting);

        assertEquals(List.of(RoomEventType.SONG_ADDED, RoomEventType.SONG_ADDED, RoomEventType.SONG_VOTED,
                RoomEventType.VOTE_REMOVED, RoomEventType.SONG_REMOVED), queueEvents());
        assertTrue(sent().stream().allMatch(n -> n.event().type() == RoomEventType.USER_JOINED
                || n.recipients().equals(Set.of(host.id(), ravi.id()))));
    }

    @Test
    void aRejectedRequestSendsNothing() {
        int before = sent().size();

        assertThrows(ApiException.class, () -> voting.vote(ravi.id(), room.id(), UUID.randomUUID()));
        assertThrows(ApiException.class, () -> queue.add(ravi.id(), room.id(), UUID.randomUUID()));

        assertEquals(before, sent().size());
    }

    @Test
    void playbackChangesAreAnnouncedOnce() {
        UUID song = newSong();
        queue.add(host.id(), room.id(), song);
        queue.add(host.id(), room.id(), song);
        UUID first = currentSession();

        playback.pause(host.id(), room.id(), first, 10);
        playback.pause(host.id(), room.id(), first, 20);
        playback.resume(host.id(), room.id(), first);
        playback.resume(host.id(), room.id(), first);
        playback.updatePosition(host.id(), room.id(), first, 11); // routine report
        playback.updatePosition(host.id(), room.id(), first, 60); // seek
        playback.next(host.id(), room.id(), first);
        playback.complete(host.id(), room.id(), currentSession());

        Set<RoomEventType> types = Set.of(RoomEventType.SONG_STARTED, RoomEventType.SONG_PAUSED,
                RoomEventType.SONG_RESUMED, RoomEventType.PLAYBACK_SEEKED, RoomEventType.SONG_SKIPPED,
                RoomEventType.SONG_COMPLETED);
        assertEquals(List.of(RoomEventType.SONG_STARTED, RoomEventType.SONG_PAUSED,
                        RoomEventType.SONG_RESUMED, RoomEventType.PLAYBACK_SEEKED, RoomEventType.SONG_SKIPPED,
                        RoomEventType.SONG_STARTED, RoomEventType.SONG_COMPLETED),
                sent().stream().map(n -> n.event().type()).filter(types::contains).toList());
    }

    private UUID currentSession() {
        return playback.get(host.id(), room.id()).current().sessionId();
    }

    private UUID newSong() {
        return songs.save(new Song("Event test", "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, true)).getId();
    }

    // Playback events are left out, so Part 4 does not change this result
    private List<RoomEventType> queueEvents() {
        Set<RoomEventType> types = Set.of(RoomEventType.SONG_ADDED, RoomEventType.SONG_VOTED,
                RoomEventType.VOTE_REMOVED, RoomEventType.SONG_REMOVED);
        return sent().stream().map(n -> n.event().type()).filter(types::contains).toList();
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