-- Separate D1 database for CINVO ratings. No email, name, free-text comment or token is stored.
CREATE TABLE IF NOT EXISTS cinvo_ratings (
  account_key TEXT PRIMARY KEY NOT NULL,
  stars INTEGER NOT NULL CHECK (stars BETWEEN 1 AND 5),
  choices TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);
