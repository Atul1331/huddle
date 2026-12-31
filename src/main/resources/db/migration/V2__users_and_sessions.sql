CREATE TABLE users (
    id           UUID        PRIMARY KEY,
    display_name VARCHAR(30) NOT NULL,
    user_type    VARCHAR(16) NOT NULL CHECK (user_type IN ('GUEST', 'REGISTERED')),
    created_at   TIMESTAMPTZ NOT NULL
);

CREATE TABLE auth_sessions (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_auth_sessions_user_id ON auth_sessions (user_id);