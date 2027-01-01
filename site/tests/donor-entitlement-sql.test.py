import pathlib, sqlite3, re, unittest
ROOT=pathlib.Path(__file__).resolve().parents[1]
class DonorEntitlementSql(unittest.TestCase):
 def setUp(self):
  self.db=sqlite3.connect(':memory:')
  self.db.execute('PRAGMA foreign_keys=ON')
  self.db.executescript((ROOT/'donations-schema.sql').read_text())
  self.db.executescript('CREATE TABLE cinvo_accounts(account_key TEXT PRIMARY KEY); INSERT INTO cinvo_accounts VALUES ("a"),("b");')
  self.db.executescript((ROOT/'donation-ranking-schema.sql').read_text())
  self.db.executescript((ROOT/'donor-entitlement-schema.sql').read_text())
  source=(ROOT/'donor-entitlement.mjs').read_text()
  self.query=re.search(r'const sql="(SELECT EXISTS\(.+?)";',source).group(1)
 def eligible(self,who='a'):return self.db.execute(self.query,(who,who)).fetchone()[0]
 def test_pending_poll_and_wrong_event_do_not_grant(self):
  self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris','p','o','CREATING',1,1)")
  self.db.execute("INSERT INTO cinvo_private_donor_claims VALUES ('d','a',1)")
  self.assertEqual(self.eligible(),0)
  self.db.execute("UPDATE donation_attempts SET status='PAID'")
  self.assertEqual(self.eligible(),0)
  self.db.execute("INSERT INTO donation_events VALUES ('e','d','other',1)")
  self.assertEqual(self.eligible(),0)
  self.db.execute("INSERT INTO donation_events VALUES ('e2','d','p',1)")
  self.assertEqual(self.eligible(),1);self.assertEqual(self.eligible('b'),0)
 def test_public_consent_also_grants_without_private_claim(self):
  self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris','p','o','PAID',1,1)")
  self.db.execute("INSERT INTO cinvo_donation_rank_claims VALUES ('d','a',1,NULL)")
  self.assertEqual(self.eligible(),0)  # No verified callback yet.
  self.db.execute("INSERT INTO donation_events VALUES ('e','d','p',1)")
  self.assertEqual(self.eligible(),1)  # Eligibility does not require a known ranking month.
  self.assertEqual(self.eligible('b'),0)
  self.db.execute("UPDATE cinvo_donation_rank_claims SET paid_at=2")
  self.assertEqual(self.eligible(),1)
 def test_attempt_and_both_consents_roll_back_together(self):
  with self.assertRaises(sqlite3.IntegrityError):
   with self.db:
    self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris',NULL,NULL,'CREATING',1,1)")
    self.db.execute("INSERT INTO cinvo_private_donor_claims VALUES ('d','a',1)")
    self.db.execute("INSERT INTO cinvo_donation_rank_claims VALUES ('d','missing',1,NULL)")
  self.assertEqual(self.db.execute("SELECT COUNT(*) FROM donation_attempts WHERE attempt_id='d'").fetchone()[0],0)
  self.assertEqual(self.db.execute("SELECT COUNT(*) FROM cinvo_private_donor_claims WHERE attempt_id='d'").fetchone()[0],0)
 def test_existing_anonymous_attempt_cannot_be_claimed_by_duplicate_insert(self):
  with self.db:self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris',NULL,NULL,'CREATING',1,1)")
  with self.assertRaises(sqlite3.IntegrityError):
   with self.db:
    self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris',NULL,NULL,'CREATING',1,1)")
    self.db.execute("INSERT INTO cinvo_private_donor_claims VALUES ('d','a',1)")
  self.assertEqual(self.db.execute("SELECT COUNT(*) FROM cinvo_private_donor_claims").fetchone()[0],0)
 def test_no_duplicate_claim_or_reassign(self):
  self.db.execute("INSERT INTO donation_attempts VALUES ('d',1000,'midtrans-qris',NULL,NULL,'CREATING',1,1)")
  self.db.execute("INSERT INTO cinvo_private_donor_claims VALUES ('d','a',1)")
  with self.assertRaises(sqlite3.IntegrityError):self.db.execute("INSERT INTO cinvo_private_donor_claims VALUES ('d','b',1)")
if __name__=='__main__':unittest.main()
