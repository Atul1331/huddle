package com.huddle.entity;

import com.huddle.enums.QueueStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One addition of a song to a room. The same song can have several entries. */
@Entity
@Table(name = "queue_entries")
public class QueueEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "song_id", nullable = false, updatable = false)
    private Song song;

    /** Null once the guest who added it has been deleted. */
    @Column(name = "added_by_user_id", updatable = false)
    private UUID addedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private QueueStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected QueueEntry() {
        // Required by JPA
    }

    public QueueEntry(UUID roomId, Song song, UUID addedByUserId, Instant createdAt) {
        this.roomId = roomId;
        this.song = song;
        this.addedByUserId = addedByUserId;
        this.status = QueueStatus.QUEUED;
        this.createdAt = createdAt;
    }

    public boolean isQueued() {
        return status == QueueStatus.QUEUED;
    }

    public boolean isAddedBy(UUID userId) {
        return userId.equals(addedByUserId);
    }

    public void remove() {
        this.status = QueueStatus.REMOVED;
    }

    public void play() {
        this.status = QueueStatus.PLAYING;
    }

    public void finish() {
        this.status = QueueStatus.PLAYED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public Song getSong() {
        return song;
    }

    public UUID getAddedByUserId() {
        return addedByUserId;
    }

    public QueueStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}