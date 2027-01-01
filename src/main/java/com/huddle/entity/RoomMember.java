package com.huddle.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One row per user per room, reused when the user rejoins. */
@Entity
@Table(name = "room_members")
public class RoomMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    /** Null once a guest has been deleted. Such a member has always left. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", updatable = false)
    private User user;

    /** The name shown in this room. Null once a guest has been deleted. */
    @Column(name = "display_name", length = 30)
    private String displayName;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    protected RoomMember() {
        // Required by JPA
    }

    public RoomMember(UUID roomId, User user, String displayName, Instant joinedAt) {
        this.roomId = roomId;
        this.user = user;
        this.displayName = displayName;
        this.joinedAt = joinedAt;
    }

    public boolean isActive() {
        return leftAt == null;
    }

    public boolean isRemoved() {
        return removedAt != null;
    }

    /** Callers must reject removed members first. */
    public void rejoin(String displayName, Instant now) {
        this.displayName = displayName;
        this.joinedAt = now;
        this.leftAt = null;
    }

    public void leave(Instant now) {
        this.leftAt = now;
    }

    public void remove(Instant now) {
        this.leftAt = now;
        this.removedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRoomId() {
        return roomId;
    }

    public User getUser() {
        return user;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }
}