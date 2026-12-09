-- Troops on the way. home_village_id owns the troops (their population counts there).
-- ATTACK and SUPPORT go from home to a target; RETURN brings survivors (and loot) back home.
CREATE TABLE movements (
    id              BIGSERIAL PRIMARY KEY,
    world_id        BIGINT      NOT NULL REFERENCES worlds (id),
    kind            VARCHAR(10) NOT NULL,
    home_village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    from_village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    to_village_id   BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    departs_at      TIMESTAMPTZ NOT NULL,
    arrives_at      TIMESTAMPTZ NOT NULL,
    timber          DOUBLE PRECISION NOT NULL DEFAULT 0,
    stone           DOUBLE PRECISION NOT NULL DEFAULT 0,
    ore             DOUBLE PRECISION NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX movements_to_idx ON movements (to_village_id, arrives_at);
CREATE INDEX movements_home_idx ON movements (home_village_id);

CREATE TABLE movement_units (
    movement_id BIGINT      NOT NULL REFERENCES movements (id) ON DELETE CASCADE,
    unit        VARCHAR(20) NOT NULL,
    count       BIGINT      NOT NULL,
    PRIMARY KEY (movement_id, unit)
);

-- Support troops standing in another village. One row per (host, home) pair.
CREATE TABLE stations (
    id              BIGSERIAL PRIMARY KEY,
    host_village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    home_village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (host_village_id, home_village_id)
);
CREATE INDEX stations_home_idx ON stations (home_village_id);

CREATE TABLE station_units (
    station_id BIGINT      NOT NULL REFERENCES stations (id) ON DELETE CASCADE,
    unit       VARCHAR(20) NOT NULL,
    count      BIGINT      NOT NULL,
    PRIMARY KEY (station_id, unit)
);

-- Battle reports. data is JSON written by the server; the client renders it.
CREATE TABLE reports (
    id          BIGSERIAL PRIMARY KEY,
    world_id    BIGINT      NOT NULL REFERENCES worlds (id),
    player_id   BIGINT      NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    kind        VARCHAR(20) NOT NULL,
    happened_at TIMESTAMPTZ NOT NULL,
    is_read     BOOLEAN     NOT NULL DEFAULT false,
    data        TEXT        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX reports_player_idx ON reports (player_id, happened_at DESC);
