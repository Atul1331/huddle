package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.QueueItemResponse;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.PlaybackSession;
import com.huddle.entity.QueueEntry;
import com.huddle.entity.Song;
import com.huddle.entity.User;
import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.UserType;
import com.huddle.repository.PlaybackSessionRepository;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PlaybackServiceTest {

    @Autowired
    private QueueService queue;

    @Autowired
    private RoomService roomService;

    @Autowired
    private PlaybackSessionRepository sessions;

    @Autowired
    private QueueEntryRepository entries;

    @Autowired
    private SongRepository songs;

    @Autowired
    private UserRepository users;

    private UserResponse host;
    private RoomResponse room;

    @BeforeEach
    void setUp() {
        host = UserResponse.from(users.save(new User("Asha", UserType.GUEST, Instant.now())));
        room = roomService.create(host, new CreateRoomRequest(null, null));
    }

    @Test
    void theFirstSongInAnIdleRoomStartsPlaying() {
        Song song = saveSong("First", true);

        List<QueueItemResponse> waiting = queue.add(host.id(), room.id(), song.getId());

        assertTrue(waiting.isEmpty());
        PlaybackSession current = current();
        assertEquals(song.getId(), current.getQueueEntry().getSong().getId());
        assertEquals(QueueStatus.PLAYING, current.getQueueEntry().getStatus());
    }

    @Test
    void laterSongsWaitTheirTurn() {
        queue.add(host.id(), room.id(), saveSong("First", true).getId());
        UUID playing = current().getId();

        List<QueueItemResponse> waiting = queue.add(host.id(), room.id(), saveSong("Second", true).getId());

        assertEquals(1, waiting.size());
        assertEquals(playing, current().getId());
    }

    @Test
    void aWithdrawnSongIsDroppedInsteadOfPlayed() {
        QueueEntry withdrawn = entries.saveAndFlush(
                new QueueEntry(room.id(), saveSong("Retired", false), host.id(), Instant.now()));
        Song song = saveSong("Next", true);

        queue.add(host.id(), room.id(), song.getId());

        assertEquals(song.getId(), current().getQueueEntry().getSong().getId());
        assertEquals(QueueStatus.REMOVED, withdrawn.getStatus());
    }

    @Test
    void closingTheRoomEndsTheCurrentSong() {
        queue.add(host.id(), room.id(), saveSong("First", true).getId());
        UUID sessionId = current().getId();

        roomService.close(host.id(), room.id());

        PlaybackSession ended = sessions.findById(sessionId).orElseThrow();
        assertEquals(PlaybackEndReason.ROOM_CLOSED, ended.getEndReason());
        assertEquals(QueueStatus.PLAYED, ended.getQueueEntry().getStatus());
    }

    @Test
    void theRoomShowsWhatIsPlaying() {
        assertEquals("IDLE", room.playback().status());

        queue.add(host.id(), room.id(), saveSong("First", true).getId());

        RoomResponse updated = roomService.get(host.id(), room.roomCode());
        assertEquals("PLAYING", updated.playback().status());
        assertEquals("First", updated.playback().current().song().title());
    }

    private PlaybackSession current() {
        return sessions.findByRoomIdAndEndedAtIsNull(room.id()).orElseThrow();
    }

    private Song saveSong(String title, boolean active) {
        return songs.saveAndFlush(new Song(title, "Tester", null, 100,
                "songs/" + UUID.randomUUID() + ".mp3", null, active));
    }
}