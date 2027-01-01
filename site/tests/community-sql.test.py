import pathlib,re,sqlite3,unittest
SITE=pathlib.Path(__file__).resolve().parents[1]
class CommunitySqlTest(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(':memory:')
        self.db.row_factory=sqlite3.Row
        self.db.execute('PRAGMA foreign_keys=ON')
        for name in ['account-schema.sql','donations-schema.sql','donation-ranking-schema.sql','coin-schema.sql','profile-schema.sql']:
            self.db.executescript((SITE/name).read_text())
        self.db.execute("INSERT INTO cinvo_accounts VALUES('a','Original',1,1)")
        self.db.execute("INSERT INTO cinvo_public_profiles(account_key,public_id,display_name,cover_id,created_at,updated_at) VALUES('a','public-a','Pena','ocean',1,1)")
        self.db.execute("INSERT INTO cinvo_coin_orders(order_key,account_key,package_code,amount,coins,status,created_at,updated_at) VALUES('o','a','mini',10000,50,'CREATING',1,1)")
        self.db.execute("UPDATE cinvo_coin_orders SET status='PAID',payment_id='pay_1',provider_order_id='ord_1',paid_at=2 WHERE order_key='o'")
        self.db.execute("INSERT INTO cinvo_comments(comment_key,account_key,provider,title_key,body,created_at,updated_at) VALUES('c','a','moboreels','title','Hello',3,3)")
        self.db.execute("UPDATE cinvo_comments SET status='visible' WHERE comment_key='c'")
        self.db.execute("INSERT INTO donation_attempts(attempt_id,amount,method,status,created_at,updated_at) VALUES('d',50000,'midtrans-qris','CREATING',1,1)")
        self.db.execute("INSERT INTO cinvo_donation_rank_claims(attempt_id,account_key,consent_at,paid_at) VALUES('d','a',1,NULL)")
        self.db.execute("UPDATE donation_attempts SET status='PAID' WHERE attempt_id='d'")
        # Simulate a previously verified provider timestamp, not webhook arrival.
        self.db.execute("UPDATE cinvo_donation_rank_claims SET paid_at=1000 WHERE attempt_id='d'")
    def tearDown(self):self.db.close()
    def test_comment_query_uses_real_database_and_separates_verified_badges(self):
        text=(SITE/'coin-comments.mjs').read_text()
        sql=re.search(r'\? "(SELECT c\.comment_key.*?)"\s*:',text,re.S).group(1)
        sql+=' ORDER BY c.created_at DESC,c.comment_key DESC LIMIT 50'
        row=self.db.execute(sql,(0,9999999999999)).fetchone()
        self.assertEqual(row['display_name'],'Pena');self.assertEqual(row['public_id'],'public-a')
        self.assertEqual(row['coin_crown'],1);self.assertEqual(row['donation_total'],50000)
        row=self.db.execute(sql,(0,2)).fetchone();self.assertEqual(row['donation_total'],0)
        self.assertNotIn('account_key',row.keys())
    def test_avatar_requires_moderation_and_approval_is_atomic(self):
        self.db.execute("INSERT INTO cinvo_avatar_submissions VALUES('one','a','private/one','pending',4,4)")
        self.assertIsNone(self.db.execute("SELECT avatar_key FROM cinvo_public_profiles WHERE account_key='a'").fetchone()[0])
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='approved',updated_at=5 WHERE upload_id='one'")
        self.assertEqual(self.db.execute("SELECT avatar_key FROM cinvo_public_profiles WHERE account_key='a'").fetchone()[0],'private/one')
        self.assertEqual(self.db.execute("SELECT action FROM cinvo_avatar_moderation WHERE upload_id='one'").fetchone()[0],'approved')
        self.db.execute("INSERT INTO cinvo_avatar_submissions VALUES('two','a','private/two','pending',6,6)")
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='approved',updated_at=7 WHERE upload_id='two'")
        self.assertEqual(self.db.execute("SELECT avatar_key FROM cinvo_public_profiles WHERE account_key='a'").fetchone()[0],'private/two')
        self.assertEqual(self.db.execute("SELECT status FROM cinvo_avatar_submissions WHERE upload_id='one'").fetchone()[0],'superseded')
        with self.assertRaises(sqlite3.IntegrityError):self.db.execute("UPDATE cinvo_avatar_moderation SET action='rejected'")
    def test_removing_approved_avatar_detaches_before_storage_delete(self):
        self.db.execute("INSERT INTO cinvo_avatar_submissions VALUES('one','a','private/one','pending',4,4)")
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='approved',updated_at=5 WHERE upload_id='one'")
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='removing_approved',updated_at=6 WHERE upload_id='one'")
        self.assertIsNone(self.db.execute("SELECT avatar_key FROM cinvo_public_profiles WHERE account_key='a'").fetchone()[0])
        with self.assertRaises(sqlite3.IntegrityError):self.db.execute("UPDATE cinvo_avatar_submissions SET status='approved' WHERE upload_id='one'")
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='removed' WHERE upload_id='one'")
        self.assertEqual(self.db.execute("SELECT status FROM cinvo_avatar_submissions WHERE upload_id='one'").fetchone()[0],'removed')
    def test_cancelled_avatar_cannot_be_approved(self):
        self.db.execute("INSERT INTO cinvo_avatar_submissions VALUES('one','a','private/one','pending',4,4)")
        self.db.execute("UPDATE cinvo_avatar_submissions SET status='removing' WHERE upload_id='one'")
        with self.assertRaises(sqlite3.IntegrityError):self.db.execute("UPDATE cinvo_avatar_submissions SET status='approved' WHERE upload_id='one'")
        self.assertIsNone(self.db.execute("SELECT avatar_key FROM cinvo_public_profiles WHERE account_key='a'").fetchone()[0])
    def test_profile_moderation_and_write_limits_schema_reapply_safely(self):
        self.db.executescript((SITE/'profile-schema.sql').read_text())
        self.assertEqual(self.db.execute('SELECT count(*) FROM cinvo_public_profiles').fetchone()[0],1)
if __name__=='__main__':unittest.main()
