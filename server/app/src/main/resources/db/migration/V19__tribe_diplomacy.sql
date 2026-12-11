-- Diplomacy between tribes. Allies and non-aggression pacts (NAP) are mutual: one tribe asks, the other accepts,
-- and then both rows exist. An enemy is marked by one tribe alone and only that tribe sees it.
CREATE TABLE tribe_relations (
    tribe_id       BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    other_tribe_id BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    kind           VARCHAR(5)  NOT NULL CHECK (kind IN ('ALLY', 'NAP', 'ENEMY')),
    created_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (tribe_id, other_tribe_id),
    CHECK (tribe_id <> other_tribe_id)
);
CREATE INDEX tribe_relations_other_idx ON tribe_relations (other_tribe_id);

-- An open offer of an alliance or a pact, waiting for the other tribe's diplomats.
CREATE TABLE tribe_relation_requests (
    from_tribe_id BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    to_tribe_id   BIGINT      NOT NULL REFERENCES tribes (id) ON DELETE CASCADE,
    kind          VARCHAR(5)  NOT NULL CHECK (kind IN ('ALLY', 'NAP')),
    requested_by  VARCHAR(24) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (from_tribe_id, to_tribe_id),
    CHECK (from_tribe_id <> to_tribe_id)
);
CREATE INDEX tribe_relation_requests_to_idx ON tribe_relation_requests (to_tribe_id);
