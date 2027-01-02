package com.huddle.service;

import com.huddle.repository.RoomRepository;
import com.huddle.websocket.PresenceRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Keeps host timers accurate and closes rooms whose host did not return. */
@Component
public class HostPresenceJob {

    private static final Logger log = LoggerFactory.getLogger(HostPresenceJob.class);

    private final RoomRepository rooms;
    private final PresenceRegistry presence;
    private final HostPresenceService hostPresence;
    private final Duration grace;

    public HostPresenceJob(RoomRepository rooms, PresenceRegistry presence, HostPresenceService hostPresence,
                           @Value("${huddle.host.reconnect-grace}") Duration grace) {
        this.rooms = rooms;
        this.presence = presence;
        this.hostPresence = hostPresence;
        this.grace = grace;
    }

    /** Hosts could not reconnect while the application was down. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void restartTimers() {
        rooms.restartHostTimers(now());
    }

    @Scheduled(initialDelayString = "${huddle.host.sweep.initial-delay}",
            fixedDelayString = "${huddle.host.sweep.interval}")
    public void sweep() {
        // Repairs anything the connect and disconnect events did not record
        rooms.findHostIdsWithoutTimer().stream()
                .filter(hostId -> !presence.isConnected(hostId))
                .forEach(this::sync);
        rooms.findHostIdsWithTimer().stream()
                .filter(presence::isConnected)
                .forEach(this::sync);

        Instant cutoff = now().minus(grace);
        rooms.findIdsDisconnectedSince(cutoff).forEach(roomId -> close(roomId, cutoff));
    }

    // One failure must not stop the other rooms
    private void sync(UUID hostId) {
        try {
            hostPresence.sync(hostId);
        } catch (RuntimeException ex) {
            log.error("Could not update the rooms of host {}", hostId, ex);
        }
    }

    private void close(UUID roomId, Instant cutoff) {
        try {
            if (hostPresence.closeIfExpired(roomId, cutoff)) {
                log.info("Closed room {} because its host did not return", roomId);
            }
        } catch (RuntimeException ex) {
            log.error("Could not close room {}", roomId, ex);
        }
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}