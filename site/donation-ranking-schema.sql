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
-- Record the server verification time once, atomically with a confirmed PAID state.
CREATE TRIGGER IF NOT EXISTS cinvo_donation_rank_paid_once
AFTER UPDATE OF status ON donation_attempts
WHEN NEW.status='PAID' AND OLD.status<>'PAID'
BEGIN
  UPDATE cinvo_donation_rank_claims SET paid_at=COALESCE(paid_at,CAST(strftime('%s','now') AS INTEGER)*1000)
  WHERE attempt_id=NEW.attempt_id;
END;
CREATE INDEX IF NOT EXISTS cinvo_donation_rank_account_paid ON cinvo_donation_rank_claims(account_key,paid_at);
