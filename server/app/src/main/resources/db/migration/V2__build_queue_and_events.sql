-- Building upgrades waiting or in progress. Cost is paid when the order is placed.
CREATE TABLE build_orders (
    id           BIGSERIAL PRIMARY KEY,
    village_id   BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    building     VARCHAR(20) NOT NULL,
    target_level INT         NOT NULL,
    timber       DOUBLE PRECISION NOT NULL,
    stone        DOUBLE PRECISION NOT NULL,
    ore          DOUBLE PRECISION NOT NULL,
    starts_at    TIMESTAMPTZ NOT NULL,
    finishes_at  TIMESTAMPTZ NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX build_orders_village_idx ON build_orders (village_id, finishes_at);

-- The single timer queue. The worker claims due rows with FOR UPDATE SKIP LOCKED and applies them.
CREATE TABLE events (
    id         BIGSERIAL PRIMARY KEY,
    world_id   BIGINT      NOT NULL REFERENCES worlds (id),
    type       VARCHAR(30) NOT NULL,
    village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    due_at     TIMESTAMPTZ NOT NULL,
    status     VARCHAR(10) NOT NULL DEFAULT 'pending',
    attempts   INT         NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    done_at    TIMESTAMPTZ
);
CREATE INDEX events_due_idx ON events (due_at) WHERE status = 'pending';
