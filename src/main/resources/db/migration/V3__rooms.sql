CREATE TABLE rooms (
    id                 UUID        PRIMARY KEY,
    room_code          VARCHAR(6)  NOT NULL UNIQUE,
    name               VARCHAR(50) NOT NULL,
    -- NULL only for a closed room whose host was deleted
    host_user_id       UUID        REFERENCES users (id) ON DELETE SET NULL,
    status             VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'CLOSED')),
    max_queue_capacity INTEGER     NOT NULL CHECK (max_queue_capacity > 0),
    created_at         TIMESTAMPTZ NOT NULL,
    closed_at          TIMESTAMPTZ,
    CONSTRAINT rooms_active_has_host CHECK (status = 'CLOSED' OR host_user_id IS NOT NULL),
    CONSTRAINT rooms_closed_at_matches_status CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL))
);

CREATE INDEX idx_rooms_host_user_id ON rooms (host_user_id);

CREATE TABLE room_members (
    id         UUID        PRIMARY KEY,
    room_id    UUID        NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    -- Kept as NULL after a guest is deleted, so participant counts stay correct
    user_id    UUID        REFERENCES users (id) ON DELETE SET NULL,
    -- The name used in this room. Cleared when a guest is deleted
    display_name VARCHAR(30),
    joined_at  TIMESTAMPTZ NOT NULL,
    left_at    TIMESTAMPTZ,
    removed_at TIMESTAMPTZ,
    CONSTRAINT room_members_one_per_user UNIQUE (room_id, user_id),
    CONSTRAINT room_members_removed_has_left CHECK (removed_at IS NULL OR left_at IS NOT NULL)
);

CREATE INDEX idx_room_members_user_id ON room_members (user_id);