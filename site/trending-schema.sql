CREATE TABLE IF NOT EXISTS cinvo_trending_daily (
  day INTEGER NOT NULL,
  provider TEXT NOT NULL,
  series_id TEXT NOT NULL,
  plays INTEGER NOT NULL,
  PRIMARY KEY (day, provider, series_id)
);
CREATE INDEX IF NOT EXISTS cinvo_trending_day ON cinvo_trending_daily(day);
