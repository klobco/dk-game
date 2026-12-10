-- Allegiance of a village (100 = fully loyal). Stored lazily like resources: the amount at allegiance_at,
-- regained over time on read. Null allegiance_at means the stored value has not changed since founding.
ALTER TABLE villages ADD COLUMN allegiance DOUBLE PRECISION NOT NULL DEFAULT 100;
ALTER TABLE villages ADD COLUMN allegiance_at TIMESTAMPTZ;
-- World multiplier on how fast villages regain allegiance (admin portal setting).
ALTER TABLE worlds ADD COLUMN allegiance_speed DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (allegiance_speed > 0);
