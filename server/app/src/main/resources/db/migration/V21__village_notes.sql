-- A player's own notes on one of their villages, shown on the village overview.
-- Keyed by player too, so a conquered village does not show the old owner's notes.
CREATE TABLE village_notes (
    village_id BIGINT NOT NULL REFERENCES villages (id) ON DELETE CASCADE,
    player_id  BIGINT NOT NULL REFERENCES players (id) ON DELETE CASCADE,
    body       TEXT   NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (village_id, player_id)
);
