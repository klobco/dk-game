-- Public links to reports. The token is the only key: anyone with the link can read the report, with the
-- parts listed in "hidden" (comma separated) removed.
CREATE TABLE report_shares (
    token      VARCHAR(40) PRIMARY KEY,
    report_id  BIGINT      NOT NULL REFERENCES reports (id) ON DELETE CASCADE,
    hidden     VARCHAR(200) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX report_shares_report_idx ON report_shares (report_id);

-- A forwarded report is a copy in the receiver's list; these say who sent it and what was hidden.
ALTER TABLE reports ADD COLUMN forwarded_by VARCHAR(64);
ALTER TABLE reports ADD COLUMN hidden VARCHAR(200) NOT NULL DEFAULT '';
