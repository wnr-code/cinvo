import pathlib
import sqlite3
import tempfile
import threading
import unittest

SITE = pathlib.Path(__file__).resolve().parents[1]

class CoinSchemaTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = pathlib.Path(self.tmp.name) / 'coins.db'
        self.db = sqlite3.connect(self.path)
        self.db.execute('PRAGMA foreign_keys=ON')
        self.db.executescript((SITE/'account-schema.sql').read_text())
        self.db.executescript((SITE/'coin-schema.sql').read_text())
        self.db.execute("INSERT INTO cinvo_accounts VALUES ('a','A',1,1)")
        self.db.commit()
    def tearDown(self):
        self.db.close()
        self.tmp.cleanup()
    def order(self, key='one'):
        self.db.execute("INSERT INTO cinvo_coin_orders(order_key,account_key,package_code,amount,coins,status,created_at,updated_at) VALUES(?,'a','mini',10000,50,'CREATING',1,1)",(key,))
    def paid(self, key='one'):
        self.db.execute("UPDATE cinvo_coin_orders SET status='PAID',payment_id=?,provider_order_id=?,paid_at=2 WHERE order_key=?",('pay_'+key,'ord_'+key,key))
    def balance(self):
        return self.db.execute("SELECT COALESCE(SUM(delta),0) FROM cinvo_coin_ledger WHERE account_key='a'").fetchone()[0]
    def comment(self, key='c1'):
        self.db.execute("INSERT INTO cinvo_comments(comment_key,account_key,provider,title_key,body,created_at,updated_at) VALUES(?,'a','moboreels','title','hello',3,3)",(key,))
    def test_credit_once_and_immutable(self):
        self.order(); self.paid(); self.paid()
        self.assertEqual(self.balance(),50)
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute("UPDATE cinvo_coin_orders SET coins=250 WHERE order_key='one'")
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute("DELETE FROM cinvo_coin_ledger")
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute("UPDATE cinvo_coin_orders SET status='PENDING' WHERE order_key='one'")
    def test_failed_debit_is_atomic_and_retry_cannot_debit_twice(self):
        with self.assertRaises(sqlite3.IntegrityError): self.comment()
        self.assertEqual(self.db.execute('SELECT COUNT(*) FROM cinvo_comments').fetchone()[0],0)
        self.assertEqual(self.balance(),0)
        self.order(); self.paid(); self.comment()
        with self.assertRaises(sqlite3.IntegrityError): self.comment()
        self.assertEqual(self.balance(),40)
        self.assertEqual(self.db.execute('SELECT status FROM cinvo_comments').fetchone()[0],'pending')
    def test_invalid_package_and_direct_paid_insert_rejected(self):
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute("INSERT INTO cinvo_coin_orders VALUES('x','a','mini',10000,250,NULL,NULL,'CREATING',1,1,NULL)")
        with self.assertRaises(sqlite3.IntegrityError): self.db.execute("INSERT INTO cinvo_coin_orders VALUES('x','a','mini',10000,50,'pay_x','ord_x','PAID',1,1,2)")
    def test_rate_limit_is_bounded_and_isolated_by_action(self):
        sql="INSERT INTO cinvo_feature_limits(account_key,action,bucket,count) VALUES(?,?,?,1) ON CONFLICT(account_key,action,bucket) DO UPDATE SET count=count+1 WHERE count<? RETURNING count"
        self.assertEqual(self.db.execute(sql,('a','coin_order',3,2)).fetchone(),(1,))
        self.assertEqual(self.db.execute(sql,('a','coin_order',3,2)).fetchone(),(2,))
        self.assertIsNone(self.db.execute(sql,('a','coin_order',3,2)).fetchone())
        self.assertEqual(self.db.execute(sql,('a','comment',3,2)).fetchone(),(1,))
        self.assertEqual(self.db.execute(sql,('a','coin_order',4,2)).fetchone(),(1,))
    def test_webhook_sql_idempotence_and_wrong_event_conflict(self):
        self.order()
        eligible="order_key=? AND amount=? AND (payment_id IS NULL OR payment_id=?) AND (provider_order_id IS NULL OR provider_order_id=?)"
        ins='INSERT OR IGNORE INTO cinvo_coin_events(event_id,order_key,payment_id,provider_order_id,amount,created_at) SELECT ?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM cinvo_coin_orders WHERE '+eligible+')'
        upd="UPDATE cinvo_coin_orders SET payment_id=COALESCE(payment_id,?),provider_order_id=COALESCE(provider_order_id,?),status='PAID',paid_at=COALESCE(paid_at,?),updated_at=? WHERE "+eligible+' AND EXISTS (SELECT 1 FROM cinvo_coin_events WHERE event_id=? AND order_key=? AND payment_id=? AND provider_order_id=? AND amount=?)'
        a=('evt','one','pay_1','ord_1',10000,5,'one',10000,'pay_1','ord_1')
        b=('pay_1','ord_1',5,5,'one',10000,'pay_1','ord_1','evt','one','pay_1','ord_1',10000)
        for _ in range(2):
            self.db.execute(ins,a);self.assertEqual(self.db.execute(upd,b).rowcount,1)
        self.assertEqual(self.balance(),50)
        self.assertEqual(self.db.execute('SELECT COUNT(*) FROM cinvo_coin_events').fetchone()[0],1)
        wrong=('pay_wrong','ord_1',5,5,'one',10000,'pay_wrong','ord_1','evt','one','pay_wrong','ord_1',10000)
        self.assertEqual(self.db.execute(upd,wrong).rowcount,0)
        self.assertEqual(self.balance(),50)
    def test_rejection_refunds_once_and_refunded_comment_cannot_publish(self):
        self.order(); self.paid(); self.comment()
        self.assertEqual(self.balance(),40)
        self.db.execute("UPDATE cinvo_comments SET status='hidden',updated_at=4 WHERE comment_key='c1'")
        self.assertEqual(self.balance(),50)
        self.db.execute("UPDATE cinvo_comments SET status='hidden',updated_at=5 WHERE comment_key='c1'")
        self.assertEqual(self.balance(),50)
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("UPDATE cinvo_comments SET status='visible',updated_at=6 WHERE comment_key='c1'")
        self.assertEqual(self.balance(),50)
    def test_hiding_previously_published_comment_does_not_automatically_refund(self):
        self.order(); self.paid(); self.comment()
        self.db.execute("UPDATE cinvo_comments SET status='visible',updated_at=4 WHERE comment_key='c1'")
        self.db.execute("UPDATE cinvo_comments SET status='hidden',updated_at=5 WHERE comment_key='c1'")
        self.assertEqual(self.balance(),40)
    def test_simultaneous_comments_cannot_overspend(self):
        self.order(); self.paid()
        for i in range(4): self.comment('old'+str(i))
        self.db.commit()
        barrier = threading.Barrier(2); results=[]
        def submit(key):
            c=sqlite3.connect(self.path,timeout=10)
            try:
                barrier.wait()
                c.execute("INSERT INTO cinvo_comments(comment_key,account_key,provider,title_key,body,created_at,updated_at) VALUES(?,'a','moboreels','title','hello',3,3)",(key,))
                c.commit(); results.append('ok')
            except sqlite3.IntegrityError:
                c.rollback(); results.append('insufficient')
            finally: c.close()
        a=threading.Thread(target=submit,args=('new1',));b=threading.Thread(target=submit,args=('new2',))
        a.start();b.start();a.join();b.join()
        self.assertCountEqual(results,['ok','insufficient'])
        self.assertEqual(self.balance(),0)

if __name__=='__main__': unittest.main()
