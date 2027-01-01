package com.huddle.repository;

import com.huddle.entity.QueueEntry;
import com.huddle.enums.QueueStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, UUID> {

    /** Entries with their songs, in one query. Not ordered: the service ranks them. */
    @EntityGraph(attributePaths = "song")
    List<QueueEntry> findByRoomIdAndStatus(UUID roomId, QueueStatus status);

    long countByRoomIdAndStatus(UUID roomId, QueueStatus status);

    Optional<QueueEntry> findByIdAndRoomId(UUID id, UUID roomId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update QueueEntry e set e.status = com.huddle.enums.QueueStatus.REMOVED
            where e.roomId = :roomId and e.status = com.huddle.enums.QueueStatus.QUEUED
            """)
    void removeAllQueued(@Param("roomId") UUID roomId);
}