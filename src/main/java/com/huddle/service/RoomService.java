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
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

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
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        RoomMember member = members.findByRoomIdAndUserId(room.getId(), user.id()).orElse(null);

        if (member == null) {
            members.save(new RoomMember(room.getId(), users.getReferenceById(user.id()), displayName, now));
        } else if (member.isRemoved()) {
            throw removedFromRoom();
        } else if (!member.isActive()) {
            member.rejoin(displayName, now);
        }
        // An active member is left unchanged, so repeating a join is harmless

        return toResponse(room);
    }

    @Transactional(readOnly = true)
    public RoomResponse get(UUID userId, String roomCode) {
        Room room = rooms.findByRoomCode(normalise(roomCode))
                .orElseThrow(RoomService::roomNotFound);
        requireOpen(room);

        RoomMember member = members.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(RoomService::notRoomMember);
        if (member.isRemoved()) {
            throw removedFromRoom();
        }
        if (!member.isActive()) {
            throw notRoomMember();
        }
        return toResponse(room);
    }

    private RoomResponse toResponse(Room room) {
        return RoomResponse.from(room, members.findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(room.getId()));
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

    // The unique constraint still protects against two requests picking the same code
    private String unusedCode() {
        String code;
        do {
            code = RoomCodes.generate();
        } while (rooms.existsByRoomCode(code));
        return code;
    }
}