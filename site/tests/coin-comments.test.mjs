import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {coinComments} from '../coin-comments.mjs';
globalThis.crypto ||= webcrypto;
const id='12345678-1234-4234-8234-123456789abc';
function environment(){
 const comments=new Map();let balance=20;
 const db={prepare(sql){let a=[];return {bind(...v){a=v;return this},async first(){if(sql.startsWith('INSERT INTO cinvo_feature_limits'))return {count:1};if(sql.includes('FROM cinvo_account_sessions'))return {account_key:'acct',display_name:'A',expires_at:Math.floor(Date.now()/1000)+300};if(sql.startsWith('SELECT account_key,provider'))return comments.get(a[0])||null;throw Error('unexpected query')},async run(){if(sql.startsWith('INSERT INTO cinvo_comments')){if(balance<10)throw Error('insufficient_coins');if(comments.has(a[0]))throw Error('unique');comments.set(a[0],{account_key:a[1],provider:a[2],title_key:a[3],body:a[4],status:'pending'});balance-=10;return {success:true}}throw Error('unexpected query')},async all(){return {results:[]}}}}};
 return {env:{CINVO_COIN_ENABLED:'true',CINVO_DISCUSSION_ENABLED:'true',CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123-abc.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40)},get balance(){return balance},comments};
}
function req(body,token='a'.repeat(43)){return new Request('https://cinvo.zevo.biz.id/api/v1/comments',{method:'POST',headers:{authorization:'Bearer '+token,'content-type':'application/json'},body:JSON.stringify(body)})}
const valid={id,provider:'moboreels',titleKey:'title',body:'Bagus'};
test('feature closed by default, authentication required',async()=>{
 assert.equal((await coinComments(req(valid),{})).status,503);
 const {env}=environment();assert.equal((await coinComments(req(valid,'bad'),env)).status,401);
});
test('Coin checkout enablement alone cannot open paid discussions',async()=>{const x=environment();delete x.env.CINVO_DISCUSSION_ENABLED;assert.equal((await coinComments(req(valid),x.env)).status,503);assert.equal(x.balance,20);assert.equal(x.comments.size,0)});
test('same intent retry does not debit twice and changed intent conflicts',async()=>{
 const x=environment();let r=await coinComments(req(valid),x.env);assert.equal(r.status,201);assert.equal((await r.json()).status,'pending');assert.equal(x.balance,10);
 r=await coinComments(req(valid),x.env);assert.equal(r.status,200);assert.equal(x.balance,10);
 r=await coinComments(req({...valid,body:'different'}),x.env);assert.equal(r.status,409);assert.equal(x.balance,10);
});
test('validation rejects malformed content before spending',async()=>{
 const x=environment();for(const bad of [{...valid,provider:'unknown'},{...valid,body:' '},{...valid,body:'x'.repeat(501)},{...valid,titleKey:'a\nb'},{...valid,extra:1}])assert.equal((await coinComments(req(bad),x.env)).status,400);
 assert.equal(x.balance,20);assert.equal(x.comments.size,0);
});
test('publishes only visible comments and validates title filter',async()=>{
 const x=environment(),headers={authorization:'Bearer '+'a'.repeat(43)};
 const r=await coinComments(new Request('https://cinvo.zevo.biz.id/api/v1/comments?provider=moboreels',{headers}),x.env);assert.equal(r.status,400);
 const ok=await coinComments(new Request('https://cinvo.zevo.biz.id/api/v1/comments',{headers}),x.env);assert.equal(ok.status,200);assert.deepEqual((await ok.json()).comments,[]);
});
test('public comment identity uses profile fields and independent verified badges without exposing account keys',async()=>{
 let query='';const db={prepare(sql){query=sql;return {bind(){return this},async first(){return {account_key:'acct',display_name:'Owner',expires_at:9999999999}},async all(){return {results:[{comment_key:id,provider:'moboreels',title_key:'t',body:'Bagus',created_at:1,display_name:'Pena',public_id:id,cover_id:'ocean',coin_crown:1,donation_total:50000,account_key:'secret'}]}}}}};
 const env={CINVO_COIN_ENABLED:'true',CINVO_DISCUSSION_ENABLED:'true',CINVO_PROFILE_ENABLED:'true',CINVO_RATINGS_DB:db,RATING_GOOGLE_WEB_CLIENT_ID:'123-abc.apps.googleusercontent.com',RATING_HMAC_KEY:'x'.repeat(40)};
 const req=new Request('https://cinvo.zevo.biz.id/api/v1/comments',{headers:{authorization:'Bearer '+'a'.repeat(43)}});const r=await coinComments(req,env);const entry=(await r.json()).comments[0];
 assert.equal(entry.displayName,'Pena');assert.equal(entry.publicProfileId,id);assert.equal(entry.coinCrown,true);assert.equal(entry.donationTier,'silver');assert.equal(entry.account_key,undefined);assert.match(query,/d.status='PAID'/);
});
