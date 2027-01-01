import { test } from 'node:test';
import assert from 'node:assert/strict';
import { webcrypto, createHmac } from 'node:crypto';
if (!globalThis.crypto) globalThis.crypto = webcrypto;
import { handlePaymentWebhook as handle } from '../payment-webhook.mjs';
const env = {CGS_WH_SECRET:'test-secret-only'};
const ts = '1800000000', now = Number(ts)*1000;
function request(event, opts={}) {
  const body = JSON.stringify(event);
  const signature = 'sha256='+createHmac('sha256',env.CGS_WH_SECRET).update(ts+'.'+body).digest('hex');
  return new Request('https://example.invalid/api/zevo-pay/webhook',{method:'POST',headers:{'X-CGS-Timestamp':opts.timestamp ?? ts,'X-CGS-Signature':opts.signature ?? signature,'X-CGS-Event-Id':opts.id ?? 'evt-1'},body});
}
const challenge = {id:'evt-1',event:'webhook.test',data:{challenge:'proof'}};
test('authenticated challenge is returned',async()=>{const res=await handle(request(challenge),env,now);assert.equal(res.status,200);assert.deepEqual(await res.json(),{event:'webhook.test',challenge:'proof'});});
test('invalid signature, stale timestamp and mismatched ID are rejected',async()=>{
 assert.equal((await handle(request(challenge,{signature:'sha256='+'0'.repeat(64)}),env,now)).status,401);
 assert.equal((await handle(request(challenge),env,now+301000)).status,401);
 assert.equal((await handle(request(challenge,{id:'wrong'}),env,now)).status,400);
});
test('paid callback fails closed until order processing is ready',async()=>{
 const res=await handle(request({id:'evt-1',event:'payment.paid',data:{status:'PAID'}}),env,now);assert.equal(res.status,503);
});
test('missing secret and oversized body fail closed',async()=>{
 assert.equal((await handle(request(challenge),{},now)).status,503);
 assert.equal((await handle(request({...challenge,data:{challenge:'x'.repeat(70000)}}),env,now)).status,413);
});

test('staged rotation accepts active, candidate and temporary previous secrets without exposing them',async()=>{
 const secrets={CGS_WH_SECRET:'active-key',CGS_WH_SECRET_NEXT:'candidate-key',CGS_WH_SECRET_PREVIOUS:'previous-key'};
 const signed=key=>'sha256='+createHmac('sha256',key).update(ts+'.'+JSON.stringify(challenge)).digest('hex');
 for(const key of Object.values(secrets)) {const r=await handle(request(challenge,{signature:signed(key)}),secrets,now);assert.equal(r.status,200);assert.deepEqual(await r.json(),{event:'webhook.test',challenge:'proof'})}
 assert.equal((await handle(request(challenge,{signature:signed('other-key')}),secrets,now)).status,401);
 assert.equal((await handle(request(challenge,{signature:signed('candidate-key')}),{CGS_WH_SECRET_NEXT:'candidate-key'},now)).status,503);
 assert.equal((await handle(request(challenge,{signature:signed('candidate-key')}),{CGS_WH_SECRET:'active-key'},now)).status,401);
});
