-- Tribes: players of one world band together. A player is in at most one tribe; the role decides what they may do
-- (FOUNDER > LEADER > DIPLOMAT > TRUSTED > MEMBER > RECRUIT, see TribeRole).
CREATE TABLE tribes (
    id                BIGSERIAL PRIMARY KEY,
    world_id          BIGINT      NOT NULL REFERENCES worlds (id),
    name              VARCHAR(40) NOT NULL,
    tag               VARCHAR(6)  NOT NULL,
    description       TEXT        NOT NULL DEFAULT '',
    announcement      TEXT        NOT NULL DEFAULT '',
    applications_open BOOLEAN     NOT NULL DEFAULT true,
    created_at        TIMESTAMPTZ NOT NULL
);
CREATE UNIQUE INDEX tribes_world_tag_uq ON tribes (world_id, lower(tag));
CREATE UNIQUE INDEX tribes_world_name_uq ON tribes (world_id, lower(name));

CREATE TABLE tribe_members (
    player_id BIGINT      PRIMARY KEY REFERENCES players (id) ON DELETE CASCADE,
    tribe_id  BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    role      VARCHAR(10) NOT NULL CHECK (role IN ('FOUNDER', 'LEADER', 'DIPLOMAT', 'TRUSTED', 'MEMBER', 'RECRUIT')),
    joined_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX tribe_members_tribe_idx ON tribe_members (tribe_id);

-- A tribe asks a player to join.
CREATE TABLE tribe_invites (
    tribe_id   BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    player_id  BIGINT      NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    invited_by BIGINT      REFERENCES players (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tribe_id, player_id)
);
CREATE INDEX tribe_invites_player_idx ON tribe_invites (player_id);

-- A player asks a tribe to let them in.
CREATE TABLE tribe_applications (
    tribe_id   BIGINT       NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    player_id  BIGINT       NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    text       VARCHAR(500) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (tribe_id, player_id)
);
CREATE INDEX tribe_applications_player_idx ON tribe_applications (player_id);

-- What happened in the tribe, shown on its overview. data holds names as they were at the time.
CREATE TABLE tribe_events (
    id          BIGSERIAL PRIMARY KEY,
    tribe_id    BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    kind        VARCHAR(30) NOT NULL,
    data        TEXT        NOT NULL,
    happened_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX tribe_events_tribe_idx ON tribe_events (tribe_id, happened_at DESC, id DESC);
