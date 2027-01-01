-- Private account linkage is separate from public-ranking consent.
-- Do not apply until the entire donation/PiP flow has been validated.
CREATE TABLE IF NOT EXISTS cinvo_private_donor_claims (
  attempt_id TEXT PRIMARY KEY NOT NULL REFERENCES donation_attempts(attempt_id),
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  consent_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_private_donor_account ON cinvo_private_donor_claims(account_key);
