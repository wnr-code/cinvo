-- Draft only. Assign account_key after verified Google/CINVO login; never use display names or email claims as account identity.
CREATE TABLE IF NOT EXISTS cinvo_moderators (
  account_key TEXT PRIMARY KEY NOT NULL REFERENCES cinvo_accounts(account_key),
  enabled INTEGER NOT NULL DEFAULT 1 CHECK(enabled IN (0,1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS cinvo_moderator_requests (
  id TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  operation TEXT NOT NULL CHECK(operation IN ('comments','avatars')),
  target_id TEXT NOT NULL,
  action TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_moderator_requests_actor ON cinvo_moderator_requests(account_key,created_at);
