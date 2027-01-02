package com.huddle.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaybackSessionTest {

    private final Instant start = Instant.parse("2027-01-01T10:00:00Z");

    @Test
    void theExpectedPositionMovesOnlyWhilePlaying() {
        UUID room = UUID.randomUUID();
        Song song = new Song("Test", "Tester", null, 100, "songs/test.mp3", null, true);
        PlaybackSession session = new PlaybackSession(room,
                new QueueEntry(room, song, UUID.randomUUID(), start), start);

        assertEquals(20, session.positionAt(start.plusSeconds(20)));
        assertEquals(100, session.positionAt(start.plusSeconds(500)));

        session.pause(30, start.plusSeconds(30));

        assertEquals(30, session.positionAt(start.plusSeconds(90)));
    }
}