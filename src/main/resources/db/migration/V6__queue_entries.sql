CREATE TABLE queue_entries (
    id               UUID        PRIMARY KEY,
    room_id          UUID        NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    song_id          UUID        NOT NULL REFERENCES songs (id),
    -- NULL once the guest who added it has been deleted
    added_by_user_id UUID        REFERENCES users (id) ON DELETE SET NULL,
    status           VARCHAR(16) NOT NULL
        CHECK (status IN ('QUEUED', 'PLAYING', 'PLAYED', 'REMOVED')),
    created_at       TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_queue_entries_room_status ON queue_entries (room_id, status);
CREATE INDEX idx_queue_entries_added_by ON queue_entries (added_by_user_id);