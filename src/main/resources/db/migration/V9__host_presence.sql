ALTER TABLE rooms ADD COLUMN host_disconnected_at TIMESTAMPTZ;

-- The closing job looks for active rooms whose host is away
CREATE INDEX idx_rooms_host_disconnected_at ON rooms (host_disconnected_at)
    WHERE status = 'ACTIVE' AND host_disconnected_at IS NOT NULL;