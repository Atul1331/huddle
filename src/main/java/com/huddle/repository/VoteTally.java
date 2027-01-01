package com.huddle.repository;

import java.util.UUID;

/** The votes on one entry. ownVotes is 1 if the asking user voted for it, otherwise 0. */
public record VoteTally(UUID queueEntryId, Long votes, Long ownVotes) {
}