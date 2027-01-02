package com.huddle.repository;

import com.huddle.entity.PlaybackSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PlaybackSessionRepository extends JpaRepository<PlaybackSession, UUID> {

    /** The room's current song, if any. */
    @EntityGraph(attributePaths = {"queueEntry", "queueEntry.song"})
    Optional<PlaybackSession> findByRoomIdAndEndedAtIsNull(UUID roomId);
}