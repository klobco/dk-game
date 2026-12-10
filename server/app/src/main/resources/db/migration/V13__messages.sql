-- Messages between players: a conversation has members and messages. A member who deletes the conversation
-- leaves it (row removed); the conversation stays for the others.
CREATE TABLE conversations (
    id              BIGSERIAL PRIMARY KEY,
    world_id        BIGINT       NOT NULL REFERENCES worlds (id),
    subject         VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    last_message_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE conversation_members (
    conversation_id BIGINT      NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    player_id       BIGINT      NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    last_read_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (conversation_id, player_id)
);
CREATE INDEX conversation_members_player_idx ON conversation_members (player_id);

CREATE TABLE messages (
    id               BIGSERIAL PRIMARY KEY,
    conversation_id  BIGINT      NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    author_player_id BIGINT      NOT NULL REFERENCES players (id),
    body             TEXT        NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL
);
CREATE INDEX messages_conversation_idx ON messages (conversation_id, created_at DESC, id DESC);
