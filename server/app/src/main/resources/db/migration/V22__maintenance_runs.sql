-- One-time data repairs done by the application at startup; a row means that repair already ran.
CREATE TABLE maintenance_runs (
    key    VARCHAR(64) PRIMARY KEY,
    ran_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
