-- Admin portal. Accounts get a role (PLAYER or ADMIN); bans can have a reason and an end.
ALTER TABLE accounts ADD COLUMN role VARCHAR(10) NOT NULL DEFAULT 'PLAYER'
    CONSTRAINT accounts_role_check CHECK (role IN ('PLAYER', 'ADMIN'));
ALTER TABLE accounts ADD COLUMN ban_reason VARCHAR(300);
ALTER TABLE accounts ADD COLUMN banned_until TIMESTAMPTZ;

-- Everything an admin changes is written down: who, what, on which target, with the details as JSON.
CREATE TABLE admin_actions (
    id          BIGSERIAL PRIMARY KEY,
    admin_id    BIGINT       NOT NULL REFERENCES accounts (id),
    action      VARCHAR(40)  NOT NULL,
    target_type VARCHAR(20)  NOT NULL,
    target_id   BIGINT,
    details     TEXT         NOT NULL DEFAULT '{}',
    created_at  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX admin_actions_created_idx ON admin_actions (created_at DESC);
