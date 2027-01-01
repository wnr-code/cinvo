-- Account association only with explicit public consent before payment creation.
CREATE TABLE IF NOT EXISTS cinvo_donation_rank_claims (
  attempt_id TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL,
  consent_at INTEGER NOT NULL,
  paid_at INTEGER,
  FOREIGN KEY (attempt_id) REFERENCES donation_attempts(attempt_id),
  FOREIGN KEY (account_key) REFERENCES cinvo_accounts(account_key)
);
CREATE INDEX IF NOT EXISTS cinvo_donation_rank_paid ON cinvo_donation_rank_claims(paid_at);
DROP TRIGGER IF EXISTS cinvo_donation_rank_paid_once;
-- The signed Zevo callback sets paid_at from the provider-confirmed payment
-- timestamp. Never infer the month from a delayed webhook's arrival time.
CREATE INDEX IF NOT EXISTS cinvo_donation_rank_account_paid ON cinvo_donation_rank_claims(account_key,paid_at);
