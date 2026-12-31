package com.huddle.service;

import com.huddle.enums.UserType;
import com.huddle.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class GuestCleanupService {

    private static final Logger log = LoggerFactory.getLogger(GuestCleanupService.class);
    private static final Duration GRACE = Duration.ofHours(1);

    private final UserRepository users;

    public GuestCleanupService(UserRepository users) {
        this.users = users;
    }

    @Scheduled(initialDelayString = "${huddle.guest-cleanup.initial-delay}",
            fixedDelayString = "${huddle.guest-cleanup.interval}")
    @Transactional
    public int removeExpiredGuests() {
        int removed = users.deleteWithoutSessionAfter(UserType.GUEST, Instant.now().minus(GRACE));
        log.info("Guest cleanup removed {} users", removed);
        return removed;
    }
}