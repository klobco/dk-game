-- World settings are multipliers on the base values in the balance data, so a future admin portal can
-- create worlds with different pace without touching the balance. Effective value = speed x modifier.
-- unit_speed: how fast armies move on the map (0.8 = slower). recruit_speed, build_speed,
-- production_speed: faster with higher values. trader_speed: merchants of the market.
ALTER TABLE worlds
    ADD COLUMN unit_speed                DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN recruit_speed             DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN build_speed               DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN production_speed          DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN trader_speed              DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN beginner_protection_hours INTEGER          NOT NULL DEFAULT 72,
    ADD CONSTRAINT worlds_modifiers_positive CHECK (
        speed > 0 AND unit_speed > 0 AND recruit_speed > 0 AND build_speed > 0
        AND production_speed > 0 AND trader_speed > 0 AND beginner_protection_hours >= 0);
