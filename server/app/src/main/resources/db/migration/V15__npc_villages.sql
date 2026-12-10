-- Barbarian and bonus villages. A bonus village carries its bonus key (see "npc.bonuses" in the balance data) and
-- keeps it when conquered, so its owner gets the bonus. Villages without an owner grow one building level at
-- grows_at; then grows_at moves on by the world's npc_growth_hours (divided by the world speed).
ALTER TABLE villages ADD COLUMN bonus VARCHAR(20);
ALTER TABLE villages ADD COLUMN grows_at TIMESTAMPTZ;

-- Densities are percent of all map tiles (0.4 on a 500 x 500 map = 1000 villages). npc_max_points stops growth.
ALTER TABLE worlds
    ADD COLUMN barbarian_density DOUBLE PRECISION NOT NULL DEFAULT 0.4,
    ADD COLUMN bonus_density     DOUBLE PRECISION NOT NULL DEFAULT 0.08,
    ADD COLUMN npc_growth_hours  DOUBLE PRECISION NOT NULL DEFAULT 8,
    ADD COLUMN npc_max_points    INTEGER          NOT NULL DEFAULT 2500,
    ADD CONSTRAINT worlds_npc_settings CHECK (barbarian_density >= 0 AND bonus_density >= 0
        AND npc_growth_hours > 0 AND npc_max_points >= 0);

CREATE INDEX villages_world_unowned_idx ON villages (world_id) WHERE player_id IS NULL;
