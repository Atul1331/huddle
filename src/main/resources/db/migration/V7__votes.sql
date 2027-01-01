CREATE TABLE votes (
    id             UUID        PRIMARY KEY,
    queue_entry_id UUID        NOT NULL REFERENCES queue_entries (id) ON DELETE CASCADE,
    -- A vote goes with its user, so guest cleanup needs no extra step
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_votes_entry_user UNIQUE (queue_entry_id, user_id)
);

CREATE INDEX idx_votes_user ON votes (user_id);