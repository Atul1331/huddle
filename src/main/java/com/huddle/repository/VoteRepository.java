package com.huddle.repository;

import com.huddle.entity.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoteRepository extends JpaRepository<Vote, UUID> {

    Optional<Vote> findByQueueEntryIdAndUserId(UUID queueEntryId, UUID userId);

    /** The user's votes that count towards the limit: those on waiting songs in this room. */
    @Query("""
            select count(v) from Vote v, QueueEntry e
            where e.id = v.queueEntryId
              and e.roomId = :roomId
              and e.status = com.huddle.enums.QueueStatus.QUEUED
              and v.userId = :userId
            """)
    long countActive(@Param("roomId") UUID roomId, @Param("userId") UUID userId);

    /** One query for the whole queue. Entries without votes are not returned. */
    @Query("""
            select new com.huddle.repository.VoteTally(
                v.queueEntryId,
                count(v),
                sum(case when v.userId = :userId then 1 else 0 end))
            from Vote v, QueueEntry e
            where e.id = v.queueEntryId
              and e.roomId = :roomId
              and e.status = com.huddle.enums.QueueStatus.QUEUED
            group by v.queueEntryId
            """)
    List<VoteTally> tallyWaiting(@Param("roomId") UUID roomId, @Param("userId") UUID userId);

    /** For members who leave or are removed. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            delete from Vote v
            where v.userId = :userId
              and v.queueEntryId in (select e.id from QueueEntry e where e.roomId = :roomId)
            """)
    void deleteByRoomAndUser(@Param("roomId") UUID roomId, @Param("userId") UUID userId);
}