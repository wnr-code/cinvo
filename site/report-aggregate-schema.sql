CREATE TABLE IF NOT EXISTS cinvo_report_buckets (
  event TEXT NOT NULL,
  stage TEXT NOT NULL,
  version TEXT NOT NULL,
  bucket INTEGER NOT NULL,
  count INTEGER NOT NULL,
  first_at INTEGER NOT NULL,
  last_at INTEGER NOT NULL,
  sent_at INTEGER,
  lease_token TEXT,
  lease_until INTEGER,
  PRIMARY KEY (event, stage, version, bucket)
);
CREATE INDEX IF NOT EXISTS cinvo_report_pending ON cinvo_report_buckets(sent_at, bucket, lease_until);
CREATE TABLE IF NOT EXISTS cinvo_report_dispatch_budget (
  bucket INTEGER PRIMARY KEY,
  attempts INTEGER NOT NULL
);
