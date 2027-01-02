package com.huddle.service;

import com.huddle.dto.AddedByResponse;
import com.huddle.dto.QueueItemResponse;
import com.huddle.entity.QueueEntry;
import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.entity.Song;
import com.huddle.enums.QueueStatus;
import com.huddle.exception.ApiException;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.SongRepository;
import com.huddle.repository.VoteRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.huddle.repository.VoteTally;
import com.huddle.enums.RoomEventType;
import com.huddle.websocket.RoomEvents;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class QueueService {

    private final QueueEntryRepository entries;
    private final SongRepository songs;
    private final RoomMemberRepository members;
    private final VoteRepository votes;
    private final RoomAccess access;
    private final SongService songService;
    private final PlaybackService playback;
    private final RoomEvents events;

    public QueueService(QueueEntryRepository entries, SongRepository songs, RoomMemberRepository members,
                        VoteRepository votes, RoomAccess access, SongService songService,
                        PlaybackService playback, RoomEvents events) {
        this.entries = entries;
        this.songs = songs;
        this.members = members;
        this.votes = votes;
        this.access = access;
        this.songService = songService;
        this.playback = playback;
        this.events = events;
    }

    /** The room row is locked, so the capacity check and the insert cannot be overtaken. */
    @Transactional
    public List<QueueItemResponse> add(UUID userId, UUID roomId, UUID songId) {
        Room room = access.lockOpenRoom(roomId);
        access.requireActiveMember(room, userId);

        Song song = songs.findById(songId)
                .filter(Song::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SONG_NOT_FOUND",
                        "Song not found."));
        if (entries.countByRoomIdAndStatus(roomId, QueueStatus.QUEUED) >= room.getMaxQueueCapacity()) {
            throw new ApiException(HttpStatus.CONFLICT, "QUEUE_FULL", "The queue is full.");
        }

        entries.save(new QueueEntry(roomId, song, userId, Instant.now().truncatedTo(ChronoUnit.MICROS)));
        events.publish(RoomEventType.SONG_ADDED, roomId, null);
        playback.startNextIfIdle(room);
        return waitingQueue(roomId, userId);
    }

    @Transactional(readOnly = true)
    public List<QueueItemResponse> get(UUID userId, UUID roomId) {
        Room room = access.openRoom(roomId);
        access.requireActiveMember(room, userId);
        return waitingQueue(roomId, userId);
    }

    /** The host can remove any waiting song; other members only the ones they added. */
    @Transactional
    public void remove(UUID userId, UUID roomId, UUID entryId) {
        Room room = access.lockOpenRoom(roomId);
        access.requireActiveMember(room, userId);

        QueueEntry entry = entries.findByIdAndRoomId(entryId, roomId)
                .filter(QueueEntry::isQueued)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_ENTRY_NOT_FOUND",
                        "That song is not in the queue."));
        if (!room.isHost(userId) && !entry.isAddedBy(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_QUEUE_ENTRY_OWNER",
                    "You can only remove songs you added.");
        }
        entry.remove();
        events.publish(RoomEventType.SONG_REMOVED, roomId, null);
    }

    /** No permission checks: callers must make their own. */
    /** No permission checks: callers must make their own. The user only affects votedByMe. */
    List<QueueItemResponse> waitingQueue(UUID roomId, UUID userId) {
        Map<UUID, VoteTally> tallies = votes.tallyWaiting(roomId, userId).stream()
                .collect(Collectors.toMap(VoteTally::queueEntryId, tally -> tally));
        Map<UUID, Integer> voteCounts = tallies.values().stream()
                .collect(Collectors.toMap(VoteTally::queueEntryId, tally -> tally.votes().intValue()));

        List<QueueEntry> ranked = QueueRanking.rank(
                entries.findByRoomIdAndStatus(roomId, QueueStatus.QUEUED), voteCounts);
        Map<UUID, String> names = displayNames(roomId, ranked);

        List<QueueItemResponse> queue = new ArrayList<>(ranked.size());
        for (QueueEntry entry : ranked) {
            UUID addedBy = entry.getAddedByUserId();
            VoteTally tally = tallies.get(entry.getId());
            queue.add(new QueueItemResponse(
                    entry.getId(),
                    queue.size() + 1,
                    voteCounts.getOrDefault(entry.getId(), 0),
                    tally != null && tally.ownVotes() > 0,
                    entry.getCreatedAt(),
                    new AddedByResponse(addedBy, addedBy == null ? null : names.get(addedBy)),
                    songService.toResponse(entry.getSong())));
        }
        return queue;
    }

    /** One query for all the names, however long the queue is. */
    private Map<UUID, String> displayNames(UUID roomId, List<QueueEntry> queue) {
        Set<UUID> userIds = queue.stream()
                .map(QueueEntry::getAddedByUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return members.findByRoomIdAndUserIdIn(roomId, userIds).stream()
                .collect(Collectors.toMap(member -> member.getUser().getId(), RoomMember::getDisplayName));
    }
}