package com.huddle.entity;

import com.huddle.enums.PlaybackEndReason;
import com.huddle.enums.PlaybackStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** One playing of a queue entry. It is open until endedAt is set. */
@Entity
@Table(name = "playback_sessions")
public class PlaybackSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "queue_entry_id", nullable = false, updatable = false)
    private QueueEntry queueEntry;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PlaybackStatus status;

    /** As last reported by the host. While playing, it was true at positionUpdatedAt. */
    @Column(name = "position_seconds", nullable = false)
    private int positionSeconds;

    @Column(name = "position_updated_at", nullable = false)
    private Instant positionUpdatedAt;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 16)
    private PlaybackEndReason endReason;

    protected PlaybackSession() {
        // Required by JPA
    }

    public PlaybackSession(UUID roomId, QueueEntry queueEntry, Instant startedAt) {
        this.roomId = roomId;
        this.queueEntry = queueEntry;
        this.status = PlaybackStatus.PLAYING;
        this.positionSeconds = 0;
        this.positionUpdatedAt = startedAt;
        this.startedAt = startedAt;
    }

    /** Pausing a paused song changes nothing. */
    public boolean pause(int position, Instant now) {
        if (status == PlaybackStatus.PAUSED) {
            return false;
        }
        status = PlaybackStatus.PAUSED;
        moveTo(position, now);
        return true;
    }

    /** Resuming a playing song changes nothing. */
    public boolean resume(Instant now) {
        if (status == PlaybackStatus.PLAYING) {
            return false;
        }
        status = PlaybackStatus.PLAYING;
        positionUpdatedAt = now;
        return true;
    }

    /** Where the song should be at the given time, going by the last report. */
    public int positionAt(Instant now) {
        if (status == PlaybackStatus.PAUSED) {
            return positionSeconds;
        }
        long expected = positionSeconds + Duration.between(positionUpdatedAt, now).toSeconds();
        return (int) Math.min(expected, queueEntry.getSong().getDurationSeconds());
    }

    /** The position is kept within the song. */
    public void moveTo(int position, Instant now) {
        positionSeconds = Math.clamp(position, 0, queueEntry.getSong().getDurationSeconds());
        positionUpdatedAt = now;
    }

    public void end(PlaybackEndReason reason, Instant now) {
        endReason = reason;
        endedAt = now;
        queueEntry.finish();
    }

    public UUID getId() {
        return id;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public QueueEntry getQueueEntry() {
        return queueEntry;
    }

    public PlaybackStatus getStatus() {
        return status;
    }

    public int getPositionSeconds() {
        return positionSeconds;
    }

    public Instant getPositionUpdatedAt() {
        return positionUpdatedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public PlaybackEndReason getEndReason() {
        return endReason;
    }
}