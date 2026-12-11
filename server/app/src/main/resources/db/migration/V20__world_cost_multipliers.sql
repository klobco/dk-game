-- More per-world multipliers on the balance data (1 = as in the balance file):
-- build_cost scales building upgrade costs, unit_cost the cost of recruiting units,
-- storage_capacity the Storehouse capacity.
ALTER TABLE worlds
    ADD COLUMN build_cost       DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN unit_cost        DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD COLUMN storage_capacity DOUBLE PRECISION NOT NULL DEFAULT 1,
    ADD CONSTRAINT worlds_cost_multipliers_positive CHECK (
        build_cost > 0 AND unit_cost > 0 AND storage_capacity > 0);
