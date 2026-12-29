-- Dedicated CINVO donation bookkeeping. No sender name, email or raw IP is stored.
CREATE TABLE IF NOT EXISTS donation_attempts (
  attempt_id TEXT PRIMARY KEY,
  amount INTEGER NOT NULL,
  method TEXT NOT NULL,
  payment_id TEXT UNIQUE,
  order_id TEXT,
  status TEXT NOT NULL DEFAULT 'CREATING',
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS donation_events (
  event_id TEXT PRIMARY KEY,
  attempt_id TEXT NOT NULL,
  payment_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  FOREIGN KEY (attempt_id) REFERENCES donation_attempts(attempt_id)
);
CREATE TABLE IF NOT EXISTS donation_limits (
  key TEXT NOT NULL,
  bucket INTEGER NOT NULL,
  count INTEGER NOT NULL,
  PRIMARY KEY (key, bucket)
);
CREATE INDEX IF NOT EXISTS donation_limits_bucket ON donation_limits(bucket);
