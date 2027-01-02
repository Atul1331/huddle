package com.huddle.entity;

import com.huddle.enums.RoomStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rooms")
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "room_code", nullable = false, unique = true, updatable = false, length = 6)
    private String roomCode;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    /** The only record of who the host is. */
    @Column(name = "host_user_id")
    private UUID hostUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RoomStatus status;

    @Column(name = "max_queue_capacity", nullable = false)
    private int maxQueueCapacity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Null while the host is connected. */
    @Column(name = "host_disconnected_at")
    private Instant hostDisconnectedAt;

    protected Room() {
        // Required by JPA
    }

    public Room(String roomCode, String name, UUID hostUserId, int maxQueueCapacity, Instant createdAt) {
        this.roomCode = roomCode;
        this.name = name;
        this.hostUserId = hostUserId;
        this.status = RoomStatus.ACTIVE;
        this.maxQueueCapacity = maxQueueCapacity;
        this.createdAt = createdAt;
    }

    public boolean isClosed() {
        return status == RoomStatus.CLOSED;
    }

    public boolean isHost(UUID userId) {
        return userId.equals(hostUserId);
    }

    public void transferHostTo(UUID userId) {
        this.hostUserId = userId;
        // The timer belonged to the previous host
        this.hostDisconnectedAt = null;
    }

    public void close(Instant now) {
        this.status = RoomStatus.CLOSED;
        this.closedAt = now;
    }

    /** False if already marked, so the grace period is not restarted. */
    public boolean markHostDisconnected(Instant now) {
        if (hostDisconnectedAt != null) {
            return false;
        }
        this.hostDisconnectedAt = now;
        return true;
    }

    /** False if the host was not marked as away. */
    public boolean markHostReconnected() {
        if (hostDisconnectedAt == null) {
            return false;
        }
        this.hostDisconnectedAt = null;
        return true;
    }

    public Instant getHostDisconnectedAt() {
        return hostDisconnectedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public String getName() {
        return name;
    }

    public UUID getHostUserId() {
        return hostUserId;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public int getMaxQueueCapacity() {
        return maxQueueCapacity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
