package com.huddle.repository;

import com.huddle.entity.RoomMember;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoomMemberRepository extends JpaRepository<RoomMember, UUID> {

    Optional<RoomMember> findByRoomIdAndUserId(UUID roomId, UUID userId);

    /** Active members with their users, in one query. */
    @EntityGraph(attributePaths = "user")
    List<RoomMember> findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(UUID roomId);
}