package com.huddle.service;

import com.huddle.entity.QueueEntry;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The one definition of queue order: most votes first, then the earliest added. */
final class QueueRanking {

    private QueueRanking() {
    }

    /** Pass waiting entries only. An entry missing from the map has no votes. */
    static List<QueueEntry> rank(List<QueueEntry> waiting, Map<UUID, Integer> voteCounts) {
        Comparator<QueueEntry> mostVotes = Comparator.comparingInt(
                (QueueEntry entry) -> voteCounts.getOrDefault(entry.getId(), 0)).reversed();

        return waiting.stream()
                .sorted(mostVotes
                        .thenComparing(QueueEntry::getCreatedAt)
                        // Only so that equal timestamps always give the same order
                        .thenComparing(QueueEntry::getId))
                .toList();
    }
}