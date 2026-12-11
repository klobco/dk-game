-- Tribe forums. Each forum is for members of min_role and up (RECRUIT = everyone in the tribe). New tribes get
-- three: general (RECRUIT), important (MEMBER) and hidden (TRUSTED); default_key names them until renamed.
CREATE TABLE tribe_forums (
    id          BIGSERIAL PRIMARY KEY,
    tribe_id    BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    name        VARCHAR(40),
    default_key VARCHAR(20),
    min_role    VARCHAR(10) NOT NULL CHECK (min_role IN ('FOUNDER', 'LEADER', 'DIPLOMAT', 'TRUSTED', 'MEMBER', 'RECRUIT')),
    position    INT         NOT NULL,
    CHECK (name IS NOT NULL OR default_key IS NOT NULL)
);
CREATE INDEX tribe_forums_tribe_idx ON tribe_forums (tribe_id, position);

-- Author names are kept as they were, so posts of players who left still show who wrote them.
CREATE TABLE tribe_threads (
    id               BIGSERIAL PRIMARY KEY,
    forum_id         BIGINT       NOT NULL REFERENCES tribe_forums (id) ON DELETE CASCADE,
    title            VARCHAR(100) NOT NULL,
    author_player_id BIGINT       REFERENCES players (id) ON DELETE SET NULL,
    author_name      VARCHAR(24)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    last_post_at     TIMESTAMPTZ  NOT NULL,
    last_author_name VARCHAR(24)  NOT NULL,
    post_count       INT          NOT NULL DEFAULT 1,
    pinned           BOOLEAN      NOT NULL DEFAULT false,
    locked           BOOLEAN      NOT NULL DEFAULT false
);
CREATE INDEX tribe_threads_forum_idx ON tribe_threads (forum_id, pinned DESC, last_post_at DESC);

CREATE TABLE tribe_posts (
    id               BIGSERIAL PRIMARY KEY,
    thread_id        BIGINT      NOT NULL REFERENCES tribe_threads (id) ON DELETE CASCADE,
    author_player_id BIGINT      REFERENCES players (id) ON DELETE SET NULL,
    author_name      VARCHAR(24) NOT NULL,
    body             TEXT        NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    edited_at        TIMESTAMPTZ
);
CREATE INDEX tribe_posts_thread_idx ON tribe_posts (thread_id, created_at, id);

-- A thread is unread for a member while its last post is newer than read_at (or than joining the tribe).
CREATE TABLE tribe_thread_reads (
    thread_id BIGINT      NOT NULL REFERENCES tribe_threads (id) ON DELETE CASCADE,
    player_id BIGINT      NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    read_at   TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (thread_id, player_id)
);

INSERT INTO tribe_forums (tribe_id, default_key, min_role, position)
SELECT id, k.key, k.role, k.pos FROM tribes
CROSS JOIN (VALUES ('general', 'RECRUIT', 1), ('important', 'MEMBER', 2), ('hidden', 'TRUSTED', 3)) AS k (key, role, pos);
