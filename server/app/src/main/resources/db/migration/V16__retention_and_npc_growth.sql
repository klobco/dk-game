-- Reports a player marks important are kept; the others are deleted after a while (game.reports.retention-days).
ALTER TABLE reports ADD COLUMN important BOOLEAN NOT NULL DEFAULT false;
CREATE INDEX reports_expiry_idx ON reports (happened_at) WHERE NOT important;
CREATE INDEX report_shares_reuse_idx ON report_shares (report_id, hidden);

-- When a world has ended, all its game data is deleted once; purged_at says it was done.
ALTER TABLE worlds ADD COLUMN purged_at TIMESTAMPTZ;

-- Barbarian growth now follows the schedule in the balance data (npc.growthDays, slower in the first weeks).
-- The world setting is a multiplier on it like the other speeds (2 = twice as fast).
ALTER TABLE worlds ADD COLUMN npc_growth_speed DOUBLE PRECISION NOT NULL DEFAULT 1;
ALTER TABLE worlds DROP CONSTRAINT worlds_npc_settings;
ALTER TABLE worlds DROP COLUMN npc_growth_hours;
ALTER TABLE worlds ADD CONSTRAINT worlds_npc_settings CHECK (barbarian_density >= 0 AND bonus_density >= 0
    AND npc_growth_speed > 0 AND npc_max_points >= 0);
