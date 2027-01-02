package com.huddle.service;

import com.huddle.dto.QueueItemResponse;
import com.huddle.entity.Room;
import com.huddle.entity.Vote;
import com.huddle.enums.RoomEventType;
import com.huddle.exception.ApiException;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.VoteRepository;
import com.huddle.websocket.RoomEvents;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Both methods lock the room row, so one user's simultaneous votes cannot pass the limit
 * and an entry cannot be removed while it is being voted on.
 */
@Service
public class VoteService {

    private final VoteRepository votes;
    private final QueueEntryRepository entries;
    private final RoomAccess access;
    private final QueueService queueService;
    private final int maxVotesPerUser;
    private final RoomEvents events;

    public VoteService(VoteRepository votes, QueueEntryRepository entries, RoomAccess access,
                       QueueService queueService, RoomEvents events,
                       @Value("${huddle.room.max-votes-per-user}") int maxVotesPerUser) {
        this.votes = votes;
        this.entries = entries;
        this.access = access;
        this.queueService = queueService;
        this.maxVotesPerUser = maxVotesPerUser;
        this.events = events;
    }

    /** Voting again for the same entry changes nothing, even when the limit is reached. */
    @Transactional
    public List<QueueItemResponse> vote(UUID userId, UUID roomId, UUID entryId) {
        requireVotableEntry(userId, roomId, entryId);

        if (votes.findByQueueEntryIdAndUserId(entryId, userId).isEmpty()) {
            if (votes.countActive(roomId, userId) >= maxVotesPerUser) {
                throw new ApiException(HttpStatus.CONFLICT, "VOTE_LIMIT_REACHED",
                        "You have used all your votes. Remove one to vote for another song.");
            }
            votes.save(new Vote(entryId, userId, Instant.now().truncatedTo(ChronoUnit.MICROS)));
            events.publish(RoomEventType.SONG_VOTED, roomId, null);
        }
        return queueService.waitingQueue(roomId, userId);
    }

    /** Removing a vote that is not there changes nothing. */
    @Transactional
    public List<QueueItemResponse> unvote(UUID userId, UUID roomId, UUID entryId) {
        requireVotableEntry(userId, roomId, entryId);

        votes.findByQueueEntryIdAndUserId(entryId, userId).ifPresent(vote -> {
            votes.delete(vote);
            events.publish(RoomEventType.VOTE_REMOVED, roomId, null);
        });
        return queueService.waitingQueue(roomId, userId);
    }

    private void requireVotableEntry(UUID userId, UUID roomId, UUID entryId) {
        Room room = access.lockOpenRoom(roomId);
        access.requireActiveMember(room, userId);

        if (entries.findByIdAndRoomId(entryId, roomId).filter(entry -> entry.isQueued()).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "QUEUE_ENTRY_NOT_FOUND",
                    "That song is not in the queue.");
        }
    }
}