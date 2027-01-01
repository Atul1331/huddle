package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.JoinRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final int maxQueueCapacity;

    public RoomService(RoomRepository rooms, RoomMemberRepository members, UserRepository users,
                       @Value("${huddle.room.max-queue-capacity}") int maxQueueCapacity) {
        this.rooms = rooms;
        this.members = members;
        this.users = users;
        this.maxQueueCapacity = maxQueueCapacity;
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

        return RoomResponse.from(room, List.of(host));
    }

    /** The room row is locked, so joins and room changes happen one at a time. */
    @Transactional
    public RoomResponse join(UserResponse user, String roomCode, JoinRoomRequest request) {
        Room room = rooms.findByRoomCodeForUpdate(normalise(roomCode))
                .orElseThrow(RoomService::roomNotFound);
        requireOpen(room);

        String displayName = Objects.requireNonNullElse(request.displayName(), user.displayName());
        RoomMember member = members.findByRoomIdAndUserId(room.getId(), user.id()).orElse(null);

        if (member == null) {
            members.save(new RoomMember(room.getId(), users.getReferenceById(user.id()), displayName, now()));
        } else if (member.isRemoved()) {
            throw removedFromRoom();
        } else if (!member.isActive()) {
            member.rejoin(displayName, now());
        }
        // An active member is left unchanged, so repeating a join is harmless

        return toResponse(room);
    }

    @Transactional(readOnly = true)
    public RoomResponse get(UUID userId, String roomCode) {
        Room room = rooms.findByRoomCode(normalise(roomCode))
                .orElseThrow(RoomService::roomNotFound);
        requireOpen(room);
        requireActiveMember(room, userId);
        return toResponse(room);
    }

    @Transactional
    public void leave(UUID userId, UUID roomId) {
        Room room = lockOpenRoom(roomId);
        RoomMember member = requireActiveMember(room, userId);
        if (room.isHost(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "HOST_CANNOT_LEAVE",
                    "Transfer host ownership or close the room before leaving.");
        }
        member.leave(now());
    }

    @Transactional
    public void removeMember(UUID hostId, UUID roomId, UUID targetId) {
        Room room = lockRoomAsHost(roomId, hostId);
        if (room.isHost(targetId)) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REMOVE_HOST", "The host cannot be removed.");
        }
        activeMember(room, targetId).remove(now());
    }

    @Transactional
    public RoomResponse transferHost(UUID hostId, UUID roomId, UUID targetId) {
        Room room = lockRoomAsHost(roomId, hostId);
        activeMember(room, targetId);
        room.transferHostTo(targetId);
        return toResponse(room);
    }

    @Transactional
    public void close(UUID hostId, UUID roomId) {
        Room room = lockRoomAsHost(roomId, hostId);
        Instant now = now();
        members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(roomId)
                .forEach(member -> member.leave(now));
        room.close(now);
    }

    private Room lockOpenRoom(UUID roomId) {
        Room room = rooms.findByIdForUpdate(roomId).orElseThrow(RoomService::roomNotFound);
        requireOpen(room);
        return room;
    }

    private Room lockRoomAsHost(UUID roomId, UUID userId) {
        Room room = lockOpenRoom(roomId);
        if (!room.isHost(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ROOM_HOST", "Only the host can do this.");
        }
        return room;
    }

    /** For the caller: explains why they have no access. */
    private RoomMember requireActiveMember(Room room, UUID userId) {
        RoomMember member = members.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(RoomService::notRoomMember);
        if (member.isRemoved()) {
            throw removedFromRoom();
        }
        if (!member.isActive()) {
            throw notRoomMember();
        }
        return member;
    }

    /** For the person the host is acting on. */
    private RoomMember activeMember(Room room, UUID userId) {
        return members.findByRoomIdAndUserId(room.getId(), userId)
                .filter(RoomMember::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND",
                        "That person is not in this room."));
    }

    private RoomResponse toResponse(Room room) {
        return RoomResponse.from(room, members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.getId()));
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

    private static void requireOpen(Room room) {
        if (room.isClosed()) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_CLOSED", "This room has closed.");
        }
    }

    private static ApiException roomNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Room not found.");
    }

    private static ApiException notRoomMember() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_ROOM_MEMBER", "You are not in this room.");
    }

    private static ApiException removedFromRoom() {
        return new ApiException(HttpStatus.FORBIDDEN, "REMOVED_FROM_ROOM", "You were removed from this room.");
    }
}