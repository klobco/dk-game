-- Units standing in a village (trained here and at home).
CREATE TABLE village_units (
    village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    unit       VARCHAR(20) NOT NULL,
    count      BIGINT      NOT NULL,
    PRIMARY KEY (village_id, unit)
);

-- A batch of units in training. Units finish one at a time:
-- finished = min(count, floor((now - starts_at) / per_unit_millis)); "done" counts those already moved home.
-- Cost is per unit and paid in full when ordering; a cancel refunds the units not yet finished.
CREATE TABLE recruit_orders (
    id              BIGSERIAL PRIMARY KEY,
    village_id      BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    building        VARCHAR(20) NOT NULL,
    unit            VARCHAR(20) NOT NULL,
    count           INT         NOT NULL CHECK (count > 0),
    done            INT         NOT NULL DEFAULT 0,
    per_unit_millis BIGINT      NOT NULL CHECK (per_unit_millis > 0),
    timber          DOUBLE PRECISION NOT NULL,
    stone           DOUBLE PRECISION NOT NULL,
    ore             DOUBLE PRECISION NOT NULL,
    starts_at       TIMESTAMPTZ NOT NULL,
    finishes_at     TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX recruit_orders_village_idx ON recruit_orders (village_id, finishes_at);
