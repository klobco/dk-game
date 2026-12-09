CREATE TABLE accounts (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    locale        VARCHAR(5)   NOT NULL DEFAULT 'en',
    skin          VARCHAR(40)  NOT NULL DEFAULT 'default',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    banned_at     TIMESTAMPTZ
);

CREATE TABLE worlds (
    id             BIGSERIAL PRIMARY KEY,
    name           VARCHAR(60)      NOT NULL UNIQUE,
    speed          DOUBLE PRECISION NOT NULL DEFAULT 1,
    map_size       INT              NOT NULL DEFAULT 500,
    config_version VARCHAR(40)      NOT NULL,
    open_for_join  BOOLEAN          NOT NULL DEFAULT TRUE,
    starts_at      TIMESTAMPTZ      NOT NULL DEFAULT now(),
    ends_at        TIMESTAMPTZ
);

CREATE TABLE players (
    id              BIGSERIAL PRIMARY KEY,
    account_id      BIGINT      NOT NULL REFERENCES accounts (id),
    world_id        BIGINT      NOT NULL REFERENCES worlds (id),
    name            VARCHAR(24) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    protected_until TIMESTAMPTZ,
    UNIQUE (account_id, world_id)
);
CREATE UNIQUE INDEX players_world_name_uq ON players (world_id, lower(name));

CREATE TABLE villages (
    id           BIGSERIAL PRIMARY KEY,
    world_id     BIGINT           NOT NULL REFERENCES worlds (id),
    player_id    BIGINT REFERENCES players (id),
    name         VARCHAR(32)      NOT NULL,
    x            INT              NOT NULL,
    y            INT              NOT NULL,
    timber       DOUBLE PRECISION NOT NULL,
    stone        DOUBLE PRECISION NOT NULL,
    ore          DOUBLE PRECISION NOT NULL,
    resources_at TIMESTAMPTZ      NOT NULL,
    created_at   TIMESTAMPTZ      NOT NULL DEFAULT now(),
    UNIQUE (world_id, x, y)
);
CREATE INDEX villages_player_idx ON villages (player_id);

CREATE TABLE village_buildings (
    village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    building   VARCHAR(20) NOT NULL,
    level      INT         NOT NULL CHECK (level >= 0),
    PRIMARY KEY (village_id, building)
);

INSERT INTO worlds (name, speed, map_size, config_version) VALUES ('World 1', 1, 500, 'default-1');
