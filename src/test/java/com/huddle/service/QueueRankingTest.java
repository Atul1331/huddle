package com.huddle.service;

import com.huddle.entity.QueueEntry;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueueRankingTest {

    private static final Instant START = Instant.parse("2027-01-01T10:00:00Z");

    @Test
    void withoutVotesTheEarliestIsFirst() {
        QueueEntry first = entry(1);
        QueueEntry second = entry(2);

        assertEquals(List.of(first, second), QueueRanking.rank(List.of(second, first), Map.of()));
    }

    @Test
    void moreVotesBeatAnEarlierAddition() {
        QueueEntry first = entry(1);
        QueueEntry second = entry(2);
        QueueEntry third = entry(3);

        var ranked = QueueRanking.rank(List.of(first, second, third),
                Map.of(second.getId(), 1, third.getId(), 2));

        assertEquals(List.of(third, second, first), ranked);
    }

    @Test
    void equalVotesKeepTheOrderOfAddition() {
        QueueEntry first = entry(1);
        QueueEntry second = entry(2);

        var ranked = QueueRanking.rank(List.of(second, first),
                Map.of(first.getId(), 1, second.getId(), 1));

        assertEquals(List.of(first, second), ranked);
    }

    private QueueEntry entry(int secondsAfterStart) {
        QueueEntry entry = new QueueEntry(UUID.randomUUID(), null, UUID.randomUUID(),
                START.plusSeconds(secondsAfterStart));
        // IDs are normally assigned when saved
        ReflectionTestUtils.setField(entry, "id", UUID.randomUUID());
        return entry;
    }
}