package com.huddle.service;

import com.huddle.entity.PlaybackSession;
import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.enums.QueueStatus;
import com.huddle.repository.PlaybackSessionRepository;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.VoteRepository;
import com.huddle.repository.VoteTally;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PlaybackService {

    private final PlaybackSessionRepository sessions;
    private final QueueEntryRepository entries;
    private final VoteRepository votes;

    public PlaybackService(PlaybackSessionRepository sessions, QueueEntryRepository entries,
                           VoteRepository votes) {
        this.sessions = sessions;
        this.entries = entries;
        this.votes = votes;
    }

    /** The caller must hold the room lock. */
    void startNextIfIdle(Room room) {
        if (sessions.findByRoomIdAndEndedAtIsNull(room.getId()).isEmpty()) {
            startNext(room);
        }
    }

    /** Starts the top-ranked song. With nothing waiting, the room stays idle. */
    private void startNext(Room room) {
        // The user ID only affects the callers' own vote tally, which is not used here
        Map<UUID, Integer> voteCounts = votes.tallyWaiting(room.getId(), room.getHostUserId()).stream()
                .collect(Collectors.toMap(VoteTally::queueEntryId, tally -> tally.votes().intValue()));
        List<QueueEntry> ranked = QueueRanking.rank(
                entries.findByRoomIdAndStatus(room.getId(), QueueStatus.QUEUED), voteCounts);

        for (QueueEntry entry : ranked) {
            // A song withdrawn from the catalogue is dropped, not played
            if (!entry.getSong().isActive()) {
                entry.remove();
                continue;
            }
            entry.play();
            sessions.save(new PlaybackSession(room.getId(), entry,
                    Instant.now().truncatedTo(ChronoUnit.MICROS)));
            return;
        }
    }
}