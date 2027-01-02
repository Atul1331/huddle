CREATE TABLE playback_sessions (
    id                  UUID        PRIMARY KEY,
    room_id             UUID        NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    -- An entry is played at most once
    queue_entry_id      UUID        NOT NULL UNIQUE REFERENCES queue_entries (id) ON DELETE CASCADE,
    -- After the session ends, the status it ended in
    status              VARCHAR(16) NOT NULL CHECK (status IN ('PLAYING', 'PAUSED')),
    position_seconds    INTEGER     NOT NULL CHECK (position_seconds >= 0),
    position_updated_at TIMESTAMPTZ NOT NULL,
    started_at          TIMESTAMPTZ NOT NULL,
    ended_at            TIMESTAMPTZ,
    end_reason          VARCHAR(16) CHECK (end_reason IN ('COMPLETED', 'SKIPPED', 'ROOM_CLOSED')),
    CONSTRAINT playback_sessions_ended_has_reason CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);

-- A room plays one song at a time
CREATE UNIQUE INDEX uq_playback_sessions_open_room ON playback_sessions (room_id) WHERE ended_at IS NULL;
CREATE INDEX idx_playback_sessions_room ON playback_sessions (room_id);