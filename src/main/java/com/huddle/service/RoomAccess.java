package com.huddle.service;

import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.exception.ApiException;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Room lookup, locking and permission checks shared by the services that act on a room.
 * The locking methods must be called inside the caller's transaction.
 */
@Component
class RoomAccess {

    private final RoomRepository rooms;
    private final RoomMemberRepository members;

    RoomAccess(RoomRepository rooms, RoomMemberRepository members) {
        this.rooms = rooms;
        this.members = members;
    }

    /** Without a lock. For reads only. */
    Room openRoom(UUID roomId) {
        Room room = rooms.findById(roomId).orElseThrow(RoomAccess::roomNotFound);
        requireOpen(room);
        return room;
    }

    Room lockOpenRoom(UUID roomId) {
        Room room = rooms.findByIdForUpdate(roomId).orElseThrow(RoomAccess::roomNotFound);
        requireOpen(room);
        return room;
    }

    Room lockRoomAsHost(UUID roomId, UUID userId) {
        Room room = lockOpenRoom(roomId);
        if (!room.isHost(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ROOM_HOST", "Only the host can do this.");
        }
        return room;
    }

    /** For the caller: explains why they have no access. */
    RoomMember requireActiveMember(Room room, UUID userId) {
        RoomMember member = members.findByRoomIdAndUserId(room.getId(), userId)
                .orElseThrow(RoomAccess::notRoomMember);
        if (member.isRemoved()) {
            throw removedFromRoom();
        }
        if (!member.isActive()) {
            throw notRoomMember();
        }
        return member;
    }

    static void requireOpen(Room room) {
        if (room.isClosed()) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_CLOSED", "This room has closed.");
        }
    }

    static ApiException roomNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "Room not found.");
    }

    static ApiException removedFromRoom() {
        return new ApiException(HttpStatus.FORBIDDEN, "REMOVED_FROM_ROOM", "You were removed from this room.");
    }

    private static ApiException notRoomMember() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_ROOM_MEMBER", "You are not in this room.");
    }
}