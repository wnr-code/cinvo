-- CINVO Coin draft migration. Do not apply to production until API, reconciliation,
-- refund policy, moderation and end-to-end tests are complete.
-- Apply after account-schema.sql in the SAME database.
CREATE TABLE IF NOT EXISTS cinvo_coin_orders (
  order_key TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  package_code TEXT NOT NULL CHECK(package_code IN ('test','mini','basic','plus')),
  amount INTEGER NOT NULL CHECK((package_code='test' AND amount=2000) OR (package_code='mini' AND amount=10000) OR (package_code='basic' AND amount=20000) OR (package_code='plus' AND amount=50000)),
  coins INTEGER NOT NULL CHECK((package_code='test' AND coins=10) OR (package_code='mini' AND coins=50) OR (package_code='basic' AND coins=100) OR (package_code='plus' AND coins=250)),
  payment_id TEXT UNIQUE,
  provider_order_id TEXT UNIQUE,
  status TEXT NOT NULL CHECK(status IN ('CREATING','PENDING','PAID','FAILED','EXPIRED','CANCELLED')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  paid_at INTEGER,
  CHECK(status<>'PAID' OR (payment_id IS NOT NULL AND provider_order_id IS NOT NULL AND paid_at IS NOT NULL))
);
CREATE TABLE IF NOT EXISTS cinvo_coin_ledger (
  entry_key TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  delta INTEGER NOT NULL CHECK(delta<>0),
  kind TEXT NOT NULL CHECK(kind IN ('topup','comment','comment_refund')),
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_coin_ledger_account ON cinvo_coin_ledger(account_key,created_at);
CREATE TABLE IF NOT EXISTS cinvo_comments (
  comment_key TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  provider TEXT NOT NULL CHECK(provider IN ('moboreels','wetv','reelshort','shortmax','netshort','flickreels','sereal')),
  title_key TEXT NOT NULL CHECK(length(title_key) BETWEEN 1 AND 256),
  body TEXT NOT NULL CHECK(length(trim(body)) BETWEEN 1 AND 500),
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','visible','hidden','deleted')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_comments_title ON cinvo_comments(provider,title_key,status,created_at DESC);
CREATE INDEX IF NOT EXISTS cinvo_comments_feed ON cinvo_comments(status,created_at DESC);

-- Create orders only in CREATING. Payment confirmation is a transition, never
-- an insert, so it cannot silently bypass the credit trigger.
CREATE TRIGGER IF NOT EXISTS cinvo_coin_order_initial_state BEFORE INSERT ON cinvo_coin_orders
WHEN NEW.status<>'CREATING'
BEGIN SELECT RAISE(ABORT,'invalid_initial_order_state'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_coin_order_immutable BEFORE UPDATE ON cinvo_coin_orders
WHEN NEW.order_key<>OLD.order_key OR NEW.account_key<>OLD.account_key OR NEW.package_code<>OLD.package_code OR NEW.amount<>OLD.amount OR NEW.coins<>OLD.coins OR NEW.created_at<>OLD.created_at OR (OLD.payment_id IS NOT NULL AND NEW.payment_id IS NOT OLD.payment_id) OR (OLD.provider_order_id IS NOT NULL AND NEW.provider_order_id IS NOT OLD.provider_order_id) OR (OLD.status='PAID' AND (NEW.status<>'PAID' OR NEW.paid_at IS NOT OLD.paid_at))
BEGIN SELECT RAISE(ABORT,'immutable_coin_order'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_coin_order_credit AFTER UPDATE OF status ON cinvo_coin_orders
WHEN NEW.status='PAID' AND OLD.status<>'PAID'
BEGIN
 INSERT INTO cinvo_coin_ledger(entry_key,account_key,delta,kind,created_at)
 VALUES('topup:'||NEW.order_key,NEW.account_key,NEW.coins,'topup',NEW.paid_at);
END;
-- Comment publication starts in moderation, and debit and insert share one
-- SQLite transaction: insufficient funds or any trigger failure rolls both back.
CREATE TRIGGER IF NOT EXISTS cinvo_comment_initial_state BEFORE INSERT ON cinvo_comments
BEGIN
 SELECT CASE WHEN NEW.status<>'pending' THEN RAISE(ABORT,'invalid_comment_state') END;
 SELECT CASE WHEN COALESCE((SELECT SUM(delta) FROM cinvo_coin_ledger WHERE account_key=NEW.account_key),0)<10 THEN RAISE(ABORT,'insufficient_coins') END;
END;
CREATE TRIGGER IF NOT EXISTS cinvo_comment_debit AFTER INSERT ON cinvo_comments
BEGIN
 INSERT INTO cinvo_coin_ledger(entry_key,account_key,delta,kind,created_at)
 VALUES('comment:'||NEW.comment_key,NEW.account_key,-10,'comment',NEW.created_at);
END;
CREATE TRIGGER IF NOT EXISTS cinvo_ledger_no_update BEFORE UPDATE ON cinvo_coin_ledger
BEGIN SELECT RAISE(ABORT,'immutable_ledger'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_ledger_no_delete BEFORE DELETE ON cinvo_coin_ledger
BEGIN SELECT RAISE(ABORT,'immutable_ledger'); END;
-- Rejecting a pending comment refunds the original ten Coins exactly once.
-- A rejected/refunded comment cannot later be published without a new purchase.
CREATE TRIGGER IF NOT EXISTS cinvo_comment_refund AFTER UPDATE OF status ON cinvo_comments
WHEN OLD.status='pending' AND NEW.status='hidden'
BEGIN
 INSERT INTO cinvo_coin_ledger(entry_key,account_key,delta,kind,created_at)
 VALUES('refund:comment:'||NEW.comment_key,NEW.account_key,10,'comment_refund',NEW.updated_at);
END;
CREATE TRIGGER IF NOT EXISTS cinvo_comment_refunded_not_publish BEFORE UPDATE OF status ON cinvo_comments
WHEN NEW.status='visible' AND EXISTS(SELECT 1 FROM cinvo_coin_ledger WHERE entry_key='refund:comment:'||NEW.comment_key)
BEGIN SELECT RAISE(ABORT,'refunded_comment'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_comment_immutable BEFORE UPDATE ON cinvo_comments
WHEN NEW.comment_key<>OLD.comment_key OR NEW.account_key<>OLD.account_key OR NEW.provider<>OLD.provider OR NEW.title_key<>OLD.title_key OR NEW.body<>OLD.body OR NEW.created_at<>OLD.created_at
BEGIN SELECT RAISE(ABORT,'immutable_comment'); END;
CREATE TABLE IF NOT EXISTS cinvo_coin_events (
  event_id TEXT PRIMARY KEY NOT NULL,
  order_key TEXT NOT NULL REFERENCES cinvo_coin_orders(order_key),
  payment_id TEXT NOT NULL,
  provider_order_id TEXT NOT NULL,
  amount INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TRIGGER IF NOT EXISTS cinvo_coin_event_no_update BEFORE UPDATE ON cinvo_coin_events
BEGIN SELECT RAISE(ABORT,'immutable_coin_event'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_coin_event_no_delete BEFORE DELETE ON cinvo_coin_events
BEGIN SELECT RAISE(ABORT,'immutable_coin_event'); END;
CREATE TABLE IF NOT EXISTS cinvo_feature_limits (
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  action TEXT NOT NULL CHECK(action IN ('coin_order','coin_status','comment')),
  bucket INTEGER NOT NULL,
  count INTEGER NOT NULL CHECK(count>0),
  PRIMARY KEY(account_key,action,bucket)
);
CREATE INDEX IF NOT EXISTS cinvo_feature_limits_bucket ON cinvo_feature_limits(bucket);
CREATE TABLE IF NOT EXISTS cinvo_comment_moderation (
  id TEXT PRIMARY KEY NOT NULL,
  comment_key TEXT NOT NULL REFERENCES cinvo_comments(comment_key),
  old_status TEXT NOT NULL,
  new_status TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS cinvo_comment_moderation_comment ON cinvo_comment_moderation(comment_key,created_at);
CREATE TRIGGER IF NOT EXISTS cinvo_moderation_no_update BEFORE UPDATE ON cinvo_comment_moderation
BEGIN SELECT RAISE(ABORT,'immutable_moderation_log'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_moderation_no_delete BEFORE DELETE ON cinvo_comment_moderation
BEGIN SELECT RAISE(ABORT,'immutable_moderation_log'); END;
