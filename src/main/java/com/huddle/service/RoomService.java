package com.huddle.service;

import com.huddle.dto.CreateRoomRequest;
import com.huddle.dto.RoomResponse;
import com.huddle.dto.UserResponse;
import com.huddle.entity.Room;
import com.huddle.entity.RoomMember;
import com.huddle.repository.RoomMemberRepository;
import com.huddle.repository.RoomRepository;
import com.huddle.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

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

    // The unique constraint still protects against two requests picking the same code
    private String unusedCode() {
        String code;
        do {
            code = RoomCodes.generate();
        } while (rooms.existsByRoomCode(code));
        return code;
    }
}