-- Ranking points of each village, updated whenever a building level changes (see GameConfig.villagePoints).
-- Existing villages are filled in at startup by PointsBackfill.
ALTER TABLE villages ADD COLUMN points BIGINT NOT NULL DEFAULT 0;
CREATE INDEX villages_world_player_idx ON villages (world_id, player_id);
