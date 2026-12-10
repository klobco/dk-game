-- Market: merchants carry resources between villages, and players post trade offers.
ALTER TABLE movements ALTER COLUMN kind TYPE VARCHAR(20);
-- Merchants travelling with a TRADE or TRADE_RETURN movement (0 for troops).
ALTER TABLE movements ADD COLUMN merchants INT NOT NULL DEFAULT 0;

-- An open offer: "count" lots, each selling sell_amount of sell_resource for buy_amount of buy_resource.
-- The seller's resources and merchants for every lot are reserved while the offer is open.
CREATE TABLE market_offers (
    id             BIGSERIAL PRIMARY KEY,
    world_id       BIGINT      NOT NULL REFERENCES worlds (id),
    village_id     BIGINT      NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    sell_resource  VARCHAR(10) NOT NULL,
    sell_amount    INT         NOT NULL CHECK (sell_amount > 0),
    buy_resource   VARCHAR(10) NOT NULL,
    buy_amount     INT         NOT NULL CHECK (buy_amount > 0),
    lots           INT         NOT NULL CHECK (lots > 0),
    merchants_each INT         NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (sell_resource <> buy_resource)
);
CREATE INDEX market_offers_world_idx ON market_offers (world_id, created_at);
CREATE INDEX market_offers_village_idx ON market_offers (village_id);
