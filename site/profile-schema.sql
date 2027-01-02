-- Draft only: apply after account-schema.sql, only after backup and integration tests.
CREATE TABLE IF NOT EXISTS cinvo_public_profiles (
  account_key TEXT PRIMARY KEY NOT NULL REFERENCES cinvo_accounts(account_key),
  public_id TEXT UNIQUE NOT NULL,
  display_name TEXT NOT NULL CHECK(length(display_name) BETWEEN 1 AND 60),
  cover_id TEXT NOT NULL DEFAULT 'aurora' CHECK(cover_id IN ('aurora','ocean','sunset')),
  avatar_key TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS cinvo_profile_limits (
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  bucket INTEGER NOT NULL,
  count INTEGER NOT NULL CHECK(count>0),
  PRIMARY KEY(account_key,bucket)
);
CREATE INDEX IF NOT EXISTS cinvo_profile_limits_bucket ON cinvo_profile_limits(bucket);
-- R2 objects are private. Only approved images may be made public.
CREATE TABLE IF NOT EXISTS cinvo_avatar_submissions (
  upload_id TEXT PRIMARY KEY NOT NULL,
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  object_key TEXT UNIQUE NOT NULL,
  status TEXT NOT NULL CHECK(status IN ('pending','removing','removed','approved','rejected','superseded','removing_approved')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS cinvo_one_pending_avatar ON cinvo_avatar_submissions(account_key) WHERE status IN ('pending','removing','removing_approved');

CREATE TABLE IF NOT EXISTS cinvo_avatar_moderation (
  id TEXT PRIMARY KEY NOT NULL,
  upload_id TEXT NOT NULL REFERENCES cinvo_avatar_submissions(upload_id),
  action TEXT NOT NULL CHECK(action IN ('approved','rejected')),
  created_at INTEGER NOT NULL
);
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_approve AFTER UPDATE OF status ON cinvo_avatar_submissions
WHEN OLD.status='pending' AND NEW.status='approved'
BEGIN
 UPDATE cinvo_public_profiles SET avatar_key=NEW.object_key,updated_at=NEW.updated_at WHERE account_key=NEW.account_key;
 SELECT CASE WHEN changes()<>1 THEN RAISE(ABORT,'avatar_profile_missing') END;
 UPDATE cinvo_avatar_submissions SET status='superseded',updated_at=NEW.updated_at WHERE account_key=NEW.account_key AND status='approved' AND upload_id<>NEW.upload_id;
 INSERT INTO cinvo_avatar_moderation(id,upload_id,action,created_at) VALUES('approve:'||NEW.upload_id,NEW.upload_id,'approved',NEW.updated_at);
END;
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_reject AFTER UPDATE OF status ON cinvo_avatar_submissions
WHEN OLD.status='removing' AND NEW.status='rejected'
BEGIN
 INSERT INTO cinvo_avatar_moderation(id,upload_id,action,created_at) VALUES('reject:'||NEW.upload_id,NEW.upload_id,'rejected',NEW.updated_at);
END;
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_audit_no_update BEFORE UPDATE ON cinvo_avatar_moderation
BEGIN SELECT RAISE(ABORT,'immutable_avatar_audit'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_audit_no_delete BEFORE DELETE ON cinvo_avatar_moderation
BEGIN SELECT RAISE(ABORT,'immutable_avatar_audit'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_initial BEFORE INSERT ON cinvo_avatar_submissions
WHEN NEW.status<>'pending'
BEGIN SELECT RAISE(ABORT,'invalid_avatar_initial_state'); END;
CREATE TRIGGER IF NOT EXISTS cinvo_avatar_transition BEFORE UPDATE ON cinvo_avatar_submissions
WHEN NEW.upload_id<>OLD.upload_id OR NEW.account_key<>OLD.account_key OR NEW.object_key<>OLD.object_key OR NEW.created_at<>OLD.created_at OR
 (NEW.status<>OLD.status AND NOT ((OLD.status='pending' AND NEW.status IN ('approved','removing')) OR (OLD.status='removing' AND NEW.status IN ('removed','rejected')) OR (OLD.status='approved' AND NEW.status IN ('superseded','removing_approved')) OR (OLD.status='removing_approved' AND NEW.status='removed')))
BEGIN SELECT RAISE(ABORT,'invalid_avatar_transition'); END;

CREATE TRIGGER IF NOT EXISTS cinvo_avatar_detach AFTER UPDATE OF status ON cinvo_avatar_submissions
WHEN OLD.status='approved' AND NEW.status='removing_approved'
BEGIN
 UPDATE cinvo_public_profiles SET avatar_key=NULL,updated_at=NEW.updated_at WHERE account_key=NEW.account_key AND avatar_key=NEW.object_key;
 SELECT CASE WHEN changes()<>1 THEN RAISE(ABORT,'avatar_profile_changed') END;
END;
-- Provenance of unmoderated imports from a verified Google login.
CREATE TABLE IF NOT EXISTS cinvo_google_avatar_imports (
  upload_id TEXT PRIMARY KEY NOT NULL REFERENCES cinvo_avatar_submissions(upload_id),
  account_key TEXT NOT NULL REFERENCES cinvo_accounts(account_key),
  created_at INTEGER NOT NULL
);
