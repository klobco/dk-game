-- Smithy: tech level per unit (0 = not researched, 1 = researched, higher = upgraded). Units known from the
-- start have no row until they are upgraded.
CREATE TABLE village_techs (
    village_id BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    unit       VARCHAR(20) NOT NULL,
    level      INT         NOT NULL CHECK (level >= 0),
    PRIMARY KEY (village_id, unit)
);

-- One research at a time per village, paid when ordered; a cancel refunds it in full.
CREATE TABLE research_orders (
    id           BIGSERIAL PRIMARY KEY,
    village_id   BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    unit         VARCHAR(20) NOT NULL,
    target_level INT         NOT NULL CHECK (target_level > 0),
    timber       DOUBLE PRECISION NOT NULL,
    stone        DOUBLE PRECISION NOT NULL,
    ore          DOUBLE PRECISION NOT NULL,
    starts_at    TIMESTAMPTZ NOT NULL,
    finishes_at  TIMESTAMPTZ NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX research_orders_village_idx ON research_orders (village_id, finishes_at);

-- Research pace is a world multiplier like the others.
ALTER TABLE worlds ADD COLUMN research_speed DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (research_speed > 0);

-- Villages that already trained units before the Smithy existed keep them researched.
INSERT INTO village_techs (village_id, unit, level)
SELECT village_id, unit, 1 FROM village_units
WHERE count > 0 AND unit NOT IN ('SHIELDBEARER', 'PIKEMAN')
ON CONFLICT DO NOTHING;
