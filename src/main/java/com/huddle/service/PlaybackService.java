package com.huddle.service;

import com.huddle.dto.AddedByResponse;
import com.huddle.dto.CurrentSongResponse;
import com.huddle.dto.PlaybackResponse;
import com.huddle.entity.PlaybackSession;
import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.QueueStatus;
import com.huddle.enums.RoomEventType;
import com.huddle.exception.ApiException;
import com.huddle.repository.PlaybackSessionRepository;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.VoteRepository;
import com.huddle.repository.VoteTally;
import com.huddle.websocket.RoomEvents;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Every change locks the room row, so a room advances one song at a time. */
@Service
public class PlaybackService {

    // A report further than this from the expected position is treated as a seek
    private static final int SEEK_TOLERANCE_SECONDS = 3;

    private final PlaybackSessionRepository sessions;
    private final QueueEntryRepository entries;
    private final VoteRepository votes;
    private final RoomMemberRepository members;
    private final RoomAccess access;
    private final SongService songService;
    private final RoomEvents events;

    public PlaybackService(PlaybackSessionRepository sessions, QueueEntryRepository entries,
                           VoteRepository votes, RoomMemberRepository members, RoomAccess access,
                           SongService songService, RoomEvents events) {
        this.sessions = sessions;
        this.entries = entries;
        this.votes = votes;
        this.members = members;
        this.access = access;
        this.songService = songService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PlaybackResponse get(UUID userId, UUID roomId) {
        Room room = access.openRoom(roomId);
        access.requireActiveMember(room, userId);
        return stateOf(roomId);
    }

    @Transactional
    public PlaybackResponse pause(UUID hostId, UUID roomId, UUID sessionId, int position) {
        access.lockRoomAsHost(roomId, hostId);
        if (requireCurrent(roomId, sessionId).pause(position, now())) {
            events.publish(RoomEventType.SONG_PAUSED, roomId, null);
        }
        return stateOf(roomId);
    }

    @Transactional
    public PlaybackResponse resume(UUID hostId, UUID roomId, UUID sessionId) {
        access.lockRoomAsHost(roomId, hostId);
        if (requireCurrent(roomId, sessionId).resume(now())) {
            events.publish(RoomEventType.SONG_RESUMED, roomId, null);
        }
        return stateOf(roomId);
    }

    /** For seeking and regular progress reports. Allowed while paused. */
    @Transactional
    public PlaybackResponse updatePosition(UUID hostId, UUID roomId, UUID sessionId, int position) {
        access.lockRoomAsHost(roomId, hostId);
        PlaybackSession session = requireCurrent(roomId, sessionId);
        Instant now = now();
        int expected = session.positionAt(now);
        session.moveTo(position, now);
        if (Math.abs(session.getPositionSeconds() - expected) > SEEK_TOLERANCE_SECONDS) {
            events.publish(RoomEventType.PLAYBACK_SEEKED, roomId, null);
        }
        return stateOf(roomId);
    }

    @Transactional
    public PlaybackResponse next(UUID hostId, UUID roomId, UUID sessionId) {
        return advance(hostId, roomId, sessionId, PlaybackEndReason.SKIPPED, RoomEventType.SONG_SKIPPED);
    }

    @Transactional
    public PlaybackResponse complete(UUID hostId, UUID roomId, UUID sessionId) {
        return advance(hostId, roomId, sessionId, PlaybackEndReason.COMPLETED, RoomEventType.SONG_COMPLETED);
    }

    /** Does nothing while the host is away. The caller must hold the room lock. */
    void startNextIfIdle(Room room) {
        if (room.getHostDisconnectedAt() == null
                && sessions.findByRoomIdAndEndedAtIsNull(room.getId()).isEmpty()) {
            startNext(room);
        }
    }

    /** The only speaker has gone. The caller must hold the room lock. */
    void pauseForAbsentHost(UUID roomId, Instant now) {
        sessions.findByRoomIdAndEndedAtIsNull(roomId).ifPresent(session -> {
            if (session.pause(session.positionAt(now), now)) {
                events.publish(RoomEventType.SONG_PAUSED, roomId, null);
            }
        });
    }

    /** The caller must hold the room lock. */
    void endForClosedRoom(UUID roomId, Instant now) {
        sessions.findByRoomIdAndEndedAtIsNull(roomId)
                .ifPresent(session -> session.end(PlaybackEndReason.ROOM_CLOSED, now));
    }

    private PlaybackResponse advance(UUID hostId, UUID roomId, UUID sessionId,
                                     PlaybackEndReason reason, RoomEventType event) {
        Room room = access.lockRoomAsHost(roomId, hostId);
        requireCurrent(roomId, sessionId).end(reason, now());
        // Written before the next session is inserted, because only one may be open
        sessions.flush();
        events.publish(event, roomId, null);
        startNext(room);
        return stateOf(roomId);
    }

    private PlaybackSession requireCurrent(UUID roomId, UUID sessionId) {
        return sessions.findByRoomIdAndEndedAtIsNull(roomId)
                .filter(session -> session.getId().equals(sessionId))
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "STALE_PLAYBACK",
                        "That song is no longer playing."));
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
            sessions.save(new PlaybackSession(room.getId(), entry, now()));
            events.publish(RoomEventType.SONG_STARTED, room.getId(), null);
            return;
        }
    }

    /** No permission checks: callers must make their own. */
    PlaybackResponse stateOf(UUID roomId) {
        return sessions.findByRoomIdAndEndedAtIsNull(roomId)
                .map(this::toResponse)
                .orElseGet(PlaybackResponse::idle);
    }

    private PlaybackResponse toResponse(PlaybackSession session) {
        QueueEntry entry = session.getQueueEntry();
        UUID addedBy = entry.getAddedByUserId();
        String name = addedBy == null ? null
                : members.findByRoomIdAndUserId(session.getRoomId(), addedBy)
                .map(RoomMember::getDisplayName)
                .orElse(null);

        return new PlaybackResponse(session.getStatus().name(), new CurrentSongResponse(
                session.getId(),
                entry.getId(),
                songService.toResponse(entry.getSong()),
                new AddedByResponse(addedBy, name),
                session.getPositionSeconds(),
                session.getPositionUpdatedAt(),
                session.getStartedAt()));
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}