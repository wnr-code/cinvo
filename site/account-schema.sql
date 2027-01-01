CREATE TABLE IF NOT EXISTS cinvo_accounts (
  account_key TEXT PRIMARY KEY NOT NULL,
  display_name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS cinvo_account_sessions (
  session_hash TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL,
  expires_at INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  FOREIGN KEY (account_key) REFERENCES cinvo_accounts(account_key)
);
CREATE INDEX IF NOT EXISTS cinvo_account_sessions_expiry ON cinvo_account_sessions(expires_at);
