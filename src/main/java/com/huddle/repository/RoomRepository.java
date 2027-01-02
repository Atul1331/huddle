package com.huddle.repository;

import com.huddle.entity.Room;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    Optional<Room> findByRoomCode(String roomCode);

    boolean existsByRoomCode(String roomCode);

    /** Locks the row until the transaction ends. Use before changing a room or its members. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.roomCode = :roomCode")
    Optional<Room> findByRoomCodeForUpdate(@Param("roomCode") String roomCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from Room r
            where r.status = com.huddle.enums.RoomStatus.ACTIVE and r.hostUserId in :hostIds
            order by r.id
            """)
    List<Room> findActiveByHostsForUpdate(@Param("hostIds") Collection<UUID> hostIds);

    @Query("""
            select distinct r.hostUserId from Room r
            where r.status = com.huddle.enums.RoomStatus.ACTIVE and r.hostDisconnectedAt is null
            """)
    List<UUID> findHostIdsWithoutTimer();

    @Query("""
            select distinct r.hostUserId from Room r
            where r.status = com.huddle.enums.RoomStatus.ACTIVE and r.hostDisconnectedAt is not null
            """)
    List<UUID> findHostIdsWithTimer();

    @Query("""
            select r.id from Room r
            where r.status = com.huddle.enums.RoomStatus.ACTIVE and r.hostDisconnectedAt <= :cutoff
            """)
    List<UUID> findIdsDisconnectedSince(@Param("cutoff") Instant cutoff);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Room r set r.hostDisconnectedAt = :now
            where r.status = com.huddle.enums.RoomStatus.ACTIVE and r.hostDisconnectedAt is not null
            """)
    void restartHostTimers(@Param("now") Instant now);
}