package com.huddle.repository;

import com.huddle.entity.RoomMember;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoomMemberRepository extends JpaRepository<RoomMember, UUID> {

    Optional<RoomMember> findByRoomIdAndUserId(UUID roomId, UUID userId);

    /** Active members with their users, in one query. */
    @EntityGraph(attributePaths = "user")
    List<RoomMember> findByRoomIdAndLeftAtIsNullOrderByJoinedAtAsc(UUID roomId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RoomMember m set m.leftAt = :now where m.roomId = :roomId and m.leftAt is null")
    void markAllLeft(@Param("roomId") UUID roomId, @Param("now") Instant now);

    /** Keeps the rows for participant counts, without the name. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RoomMember m
            set m.displayName = null, m.leftAt = coalesce(m.leftAt, :now)
            where m.user.id in :userIds
            """)
    void anonymise(@Param("userIds") Collection<UUID> userIds, @Param("now") Instant now);

    /** Includes people who have left, to name who added a song. */
    @EntityGraph(attributePaths = "user")
    List<RoomMember> findByRoomIdAndUserIdIn(UUID roomId, Collection<UUID> userIds);


    @Query("select m.user.id from RoomMember m where m.roomId = :roomId and m.leftAt is null")
    List<UUID> findActiveUserIds(@Param("roomId") UUID roomId);

    @Query("select distinct m.roomId from RoomMember m where m.user.id in :userIds and m.leftAt is null")
    List<UUID> findRoomIdsWithActiveMembers(@Param("userIds") Collection<UUID> userIds);
}