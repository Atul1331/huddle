package com.huddle.service;

import com.huddle.dto.*;
import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.enums.RoomEventType;
import com.huddle.exception.ApiException;
import com.huddle.repository.QueueEntryRepository;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import com.huddle.websocket.PresenceRegistry;
import com.huddle.websocket.RoomEvents;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.huddle.repository.VoteRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class RoomService {

    private final RoomRepository rooms;
    private final RoomMemberRepository members;
    private final UserRepository users;
    private final RoomAccess access;
    private final QueueEntryRepository entries;
    private final QueueService queueService;
    private final int maxQueueCapacity;
    private final int maxVotesPerUser;
    private final VoteRepository votes;
    private final PlaybackService playback;
    private final RoomEvents events;
    private final PresenceRegistry presence;

    public RoomService(RoomRepository rooms, RoomMemberRepository members, UserRepository users,
                       RoomAccess access, QueueEntryRepository entries, QueueService queueService, VoteRepository votes,
                       @Value("${huddle.room.max-queue-capacity}") int maxQueueCapacity,
                       @Value("${huddle.room.max-votes-per-user}") int maxVotesPerUser,
                       PlaybackService playback, RoomEvents events, PresenceRegistry presence) {
        this.rooms = rooms;
        this.members = members;
        this.users = users;
        this.access = access;
        this.entries = entries;
        this.queueService = queueService;
        this.maxQueueCapacity = maxQueueCapacity;
        this.maxVotesPerUser = maxVotesPerUser;
        this.votes = votes;
        this.playback = playback;
        this.events = events;
        this.presence = presence;
    }

    /** The room and the host's membership are saved together, or not at all. */
    @Transactional
    public RoomResponse create(UserResponse creator, CreateRoomRequest request) {
        String displayName = Objects.requireNonNullElse(request.displayName(), creator.displayName());
        String name = Objects.requireNonNullElse(request.name(), displayName + "'s room");
        Instant now = now();

        Room room = rooms.save(new Room(unusedCode(), name, creator.id(), maxQueueCapacity, now));
        // A reference avoids loading the user again
        RoomMember host = members.save(
                new RoomMember(room.getId(), users.getReferenceById(creator.id()), displayName, now));

        // A new room is idle and has an empty queue
        return RoomResponse.from(room, List.of(host), PlaybackResponse.idle(), List.of(), maxVotesPerUser);
    }

    /** The room row is locked, so joins and room changes happen one at a time. */
    @Transactional
    public RoomResponse join(UserResponse user, String roomCode, JoinRoomRequest request) {
        Room room = rooms.findByRoomCodeForUpdate(normalise(roomCode))
                .orElseThrow(RoomAccess::roomNotFound);
        RoomAccess.requireOpen(room);

        String displayName = Objects.requireNonNullElse(request.displayName(), user.displayName());
        RoomMember member = members.findByRoomIdAndUserId(room.getId(), user.id()).orElse(null);
        boolean joined = true;

        if (member == null) {
            members.save(new RoomMember(room.getId(), users.getReferenceById(user.id()), displayName, now()));
        } else if (member.isRemoved()) {
            throw RoomAccess.removedFromRoom();
        } else if (!member.isActive()) {
            member.rejoin(displayName, now());
        } else {
            joined = false; // repeating a join is harmless
        }

        if (joined) {
            events.publish(RoomEventType.USER_JOINED, room.getId(), user.id());
        }
        return toResponse(room, user.id());
    }

    @Transactional(readOnly = true)
    public RoomResponse get(UUID userId, String roomCode) {
        Room room = rooms.findByRoomCode(normalise(roomCode))
                .orElseThrow(RoomAccess::roomNotFound);
        RoomAccess.requireOpen(room);
        access.requireActiveMember(room, userId);
        return toResponse(room, userId);
    }

    @Transactional
    public void leave(UUID userId, UUID roomId) {
        Room room = access.lockOpenRoom(roomId);
        RoomMember member = access.requireActiveMember(room, userId);
        if (room.isHost(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "HOST_CANNOT_LEAVE",
                    "Transfer host ownership or close the room before leaving.");
        }
        member.leave(now());
        votes.deleteByRoomAndUser(roomId, userId);
        events.publish(RoomEventType.USER_LEFT, roomId, userId);
    }

    @Transactional
    public void removeMember(UUID hostId, UUID roomId, UUID targetId) {
        Room room = access.lockRoomAsHost(roomId, hostId);
        if (room.isHost(targetId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REMOVE_HOST", "The host cannot be removed.");
        }
        activeMember(room, targetId).remove(now());
        votes.deleteByRoomAndUser(roomId, targetId);
        events.publish(RoomEventType.USER_REMOVED, roomId, targetId);
    }

    @Transactional
    public RoomResponse transferHost(UUID hostId, UUID roomId, UUID targetId) {
        Room room = access.lockRoomAsHost(roomId, hostId);
        activeMember(room, targetId);
        if (!room.isHost(targetId)) {
            room.transferHostTo(targetId);
            events.publish(RoomEventType.HOST_CHANGED, roomId, targetId);
            // An offline new host gets a timer from the closing job (Part 3)
            if (presence.isConnected(targetId)) {
                playback.startNextIfIdle(room);
            }
        }
        return toResponse(room, hostId);
    }

    @Transactional
    public void close(UUID hostId, UUID roomId) {
        Room room = access.lockRoomAsHost(roomId, hostId);
        Instant now = now();
        // Read before everyone is marked as left
        List<UUID> recipients = events.activeUserIds(roomId);
        members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(roomId)
                .forEach(member -> member.leave(now));
        room.close(now);
        playback.endForClosedRoom(roomId, now);
        events.publish(RoomEventType.ROOM_CLOSED, roomId, null, recipients);
        // Last: this bulk update clears the persistence context, after saving the changes above
        entries.removeAllQueued(roomId);
    }

    /** For the person the host is acting on. */
    private RoomMember activeMember(Room room, UUID userId) {
        return members.findByRoomIdAndUserId(room.getId(), userId)
                .filter(RoomMember::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND",
                        "That person is not in this room."));
    }

    private RoomResponse toResponse(Room room, UUID userId) {
        return RoomResponse.from(room, members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.getId()),
                playback.stateOf(room.getId()), queueService.waitingQueue(room.getId(), userId), maxVotesPerUser);
    }

    // The unique constraint still protects against two requests picking the same code
    private String unusedCode() {
        String code;
        do {
            code = RoomCodes.generate();
        } while (rooms.existsByRoomCode(code));
        return code;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static String normalise(String roomCode) {
        return roomCode.strip().toUpperCase(Locale.ROOT);
    }
}