import {test} from 'node:test';import assert from 'node:assert/strict';import {processDonationPaid,confirmedPaymentTimestamp} from '../donation.mjs';
const id='12345678-1234-4234-8234-123456789abc',pid='pay_123456',oid='ord_123456';
function fixture(claim=true){let batches=0,statements=[];const now=Date.now();const db={prepare(sql){let args=[];return{sql,bind(...v){args=v;return this},args(){return args},async first(){if(sql.startsWith('SELECT * FROM donation_attempts'))return {attempt_id:id,amount:15000,payment_id:pid,order_id:oid,created_at:now-20000};if(sql.startsWith('SELECT account_key FROM cinvo_donation_rank_claims'))return claim?{account_key:'a'}:null;throw Error(sql)}}},async batch(items){batches++;statements=items;return items.map(()=>({success:true,meta:{changes:1}}))}};return {env:{DONATION_DB:db,CINVO_DONOR_RANKING_SCHEMA:'true'},get batches(){return batches},get statements(){return statements},now}}
function event(paidAt,source='provider_paid_at'){return {id:'cgs_test',event:'payment.paid',data:{external_reference:id,payment_id:pid,order_id:oid,amount:15000,currency:'IDR',status:'PAID',...(paidAt?{paid_at:paidAt,paid_at_source:source}:{})}}}
test('ranking records provider-confirmed time atomically with paid status',async()=>{const x=fixture(),paid=new Date(x.now-10000).toISOString();assert.equal(await processDonationPaid(event(paid),x.env),true);assert.equal(x.batches,1);assert.equal(x.statements.length,3);assert.match(x.statements[2].sql,/cinvo_donation_rank_claims/);assert.equal(x.statements[2].args()[0],Date.parse(paid));assert.equal(x.statements[2].args()[1],id)});
test('unreliable or invalid timestamp never blocks donation or assigns a false month',async()=>{for(const ev of [event(),event(new Date(Date.now()+3600000).toISOString()),event(new Date().toISOString(),'received_at'),event(new Date().toISOString(),'provider_created_at')]){const x=fixture();assert.equal(await processDonationPaid(ev,x.env),true);assert.equal(x.batches,1);assert.equal(x.statements.length,2)}});
test('anonymous donation stays compatible when provider timestamp is unavailable',async()=>{const x=fixture(false);assert.equal(await processDonationPaid(event(),x.env),true);assert.equal(x.statements.length,2)});

test('signed, delayed callback preserves Jakarta payment month and replay is idempotent',async t=>{
 const {webcrypto,createHmac}=await import('node:crypto');if(!globalThis.crypto)globalThis.crypto=webcrypto;
 const {handlePaymentWebhook}=await import('../payment-webhook.mjs');const {monthWindow}=await import('../donation-ranking.mjs');
 const paid=Date.parse('2026-11-30T16:58:00.000Z'),received=Date.parse('2026-11-30T17:05:00.000Z');
 t.mock.method(Date,'now',()=>received);let verifiedTime=null;const seen=new Map();
 const db={prepare(sql){let args=[];return {sql,bind(...v){args=v;return this},args:()=>args,async first(){if(sql.startsWith('SELECT * FROM donation_attempts'))return {attempt_id:id,amount:15000,payment_id:pid,order_id:oid,created_at:paid-60000};throw Error(sql)}}},async batch(items){const eventId=items[0].args()[0];if(!seen.has(eventId))seen.set(eventId,true);if(verifiedTime===null)verifiedTime=items[2].args()[0];return items.map(()=>({success:true,meta:{changes:1}}))}};
 const env={DONATION_DB:db,CINVO_DONOR_RANKING_SCHEMA:'true',CGS_WH_SECRET:'test-secret'};
 const ev=event(new Date(paid).toISOString()),raw=JSON.stringify(ev),timestamp=String(Math.floor(received/1000));
 const request=signature=>new Request('https://cinvo.zevo.biz.id/api/zevo-pay/webhook',{method:'POST',headers:{'X-CGS-Timestamp':timestamp,'X-CGS-Signature':signature,'X-CGS-Event-Id':ev.id},body:raw});
 const signature='sha256='+createHmac('sha256',env.CGS_WH_SECRET).update(timestamp+'.'+raw).digest('hex');
 assert.equal((await handlePaymentWebhook(request('sha256='+ '0'.repeat(64)),env,received)).status,401);assert.equal(seen.size,0);
 assert.equal((await handlePaymentWebhook(request(signature),env,received)).status,200);assert.equal((await handlePaymentWebhook(request(signature),env,received)).status,200);
 assert.equal(seen.size,1);assert.equal(verifiedTime,paid);assert.equal(monthWindow(verifiedTime).label,'2026-11');assert.equal(monthWindow(received).label,'2026-12');
});

test('invalid calendar dates and offsets cannot be normalized into a ranking month',()=>{
 for(const value of ['2026-02-30T12:00:00Z','2025-02-29T12:00:00Z','2026-04-31T12:00:00Z','2026-01-01T24:00:00Z','2026-01-01T12:00:00+24:00','2026-01-01T12:00:00+07:60','2026-01-01T12:00:60Z','2026-01-01T12:00:00','not-a-date'])assert.equal(confirmedPaymentTimestamp(value),null,value);
 assert.equal(confirmedPaymentTimestamp('2024-02-29T12:00:00+07:00'),Date.parse('2024-02-29T05:00:00Z'));
});
