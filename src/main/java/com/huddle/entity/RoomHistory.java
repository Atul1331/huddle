package com.huddle.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/** Written once, when a room closes. */
@Entity
@Table(name = "room_history")
public class RoomHistory implements Persistable<UUID> {

    @Id
    @Column(name = "room_id")
    private UUID roomId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at", nullable = false, updatable = false)
    private Instant endedAt;

    @Column(name = "unique_participant_count", nullable = false, updatable = false)
    private int uniqueParticipantCount;

    @Column(name = "songs_played_count", nullable = false, updatable = false)
    private int songsPlayedCount;

    // The ID is set by us, so save() needs telling that this is an insert
    @Transient
    private boolean isNew = true;

    protected RoomHistory() {
        // Required by JPA
    }

    public RoomHistory(UUID roomId, Instant startedAt, Instant endedAt,
                       int uniqueParticipantCount, int songsPlayedCount) {
        this.roomId = roomId;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.uniqueParticipantCount = uniqueParticipantCount;
        this.songsPlayedCount = songsPlayedCount;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        isNew = false;
    }

    @Override
    public UUID getId() {
        return roomId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public int getUniqueParticipantCount() {
        return uniqueParticipantCount;
    }

    public int getSongsPlayedCount() {
        return songsPlayedCount;
    }
}