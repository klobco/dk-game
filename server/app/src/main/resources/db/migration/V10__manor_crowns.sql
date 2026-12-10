-- Manor: gold crowns minted by a player. Crowns are not spent one by one: a player's envoys and extra
-- villages lock 1 + 2 + ... + N of the crowns minted (the Nth envoy needs N), so a dead envoy frees its
-- crowns again. See ConquestSettings.
ALTER TABLE players ADD COLUMN crowns_minted BIGINT NOT NULL DEFAULT 0 CHECK (crowns_minted >= 0);
-- World multiplier on the resources one gold crown costs (admin portal setting).
ALTER TABLE worlds ADD COLUMN crown_cost DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (crown_cost > 0);
