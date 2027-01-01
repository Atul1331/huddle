CREATE TABLE songs (
    id               UUID         PRIMARY KEY,
    title            VARCHAR(150) NOT NULL,
    artist           VARCHAR(100) NOT NULL,
    album            VARCHAR(150),
    duration_seconds INTEGER      NOT NULL CHECK (duration_seconds > 0),
    -- File names inside the bucket, not full URLs
    audio_key        VARCHAR(255) NOT NULL UNIQUE,
    artwork_key      VARCHAR(255),
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE
);