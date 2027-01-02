-- Summary of a closed room. The name stays in rooms
CREATE TABLE room_history (
    room_id                  UUID        PRIMARY KEY REFERENCES rooms (id) ON DELETE CASCADE,
    started_at               TIMESTAMPTZ NOT NULL,
    ended_at                 TIMESTAMPTZ NOT NULL,
    unique_participant_count INTEGER     NOT NULL CHECK (unique_participant_count >= 0),
    songs_played_count       INTEGER     NOT NULL CHECK (songs_played_count >= 0),
    CONSTRAINT room_history_ends_after_start CHECK (ended_at >= started_at)
);