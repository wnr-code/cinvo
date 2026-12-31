import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {clientReport} from '../client-report.mjs';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const env={LAPORAN_APP_KEY:'secret'};
function req(body,headers={}) {return new Request('https://cinvo.zevo.biz.id/api/v1/client-report',{method:'POST',headers:{'content-type':'application/json','CF-Connecting-IP':'192.0.2.1',...headers},body})}
function cache(){const data=new Map();return {match:async r=>data.get(r.url),put:async (r,v)=>data.set(r.url,v)}}
test('accepts only predefined event and throttles duplicate without client content',async()=>{
 const c=cache(),pending=[],ctx={waitUntil:p=>pending.push(p)};
 const old=globalThis.fetch;let sent;globalThis.fetch=async (url,options)=>{sent={url,options};return new Response('',{status:200})};
 try {
  assert.equal((await clientReport(req('{"event":"android_video_failure"}'),env,ctx,c)).status,202);
  await Promise.all(pending);
  assert.equal(JSON.parse(sent.options.body).metadata.category,'android_video_failure');
  assert.equal((await clientReport(req('{"event":"android_video_failure"}'),env,ctx,c)).status,429);
  assert.equal((await clientReport(req('{"event":"android_video_failure"}',{'CF-Connecting-IP':'192.0.2.2'}),env,ctx,c)).status,429);
  assert.equal((await clientReport(req('{"event":"android_reelshort_video_failure"}'),env,ctx,cache())).status,202);
  assert.equal((await clientReport(req('{"event":"android_crash","url":"secret"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"other"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"android_caption_failure","version":"0.3.0"}'),env,ctx,cache())).status,202);
  assert.equal((await clientReport(req('{"event":"android_caption_failure","version":"bad secret"}'),env,ctx,cache())).status,400);
 } finally {globalThis.fetch=old}
});
test('rejects missing limiter, missing IP, oversized payload and foreign origin',async()=>{
 const ctx={waitUntil:()=>{}};
 assert.equal((await clientReport(req('{"event":"android_crash"}'),env,ctx,null)).status,503);
 assert.equal((await clientReport(new Request('https://cinvo.zevo.biz.id/api/v1/client-report',{method:'POST',headers:{'content-type':'application/json'},body:'{}'}),env,ctx,cache())).status,403);
 assert.equal((await clientReport(req('x'.repeat(129)),env,ctx,cache())).status,413);
 assert.equal((await clientReport(req('{"event":"android_crash"}',{origin:'https://evil.example'}),env,ctx,cache())).status,403);
});
test('does not acknowledge or suppress retry when relay fails',async()=>{
 const c=cache(),ctx={waitUntil:()=>{}};let calls=0;const old=globalThis.fetch;
 globalThis.fetch=async()=>{calls++;return new Response('',{status:503})};
 try {assert.equal((await clientReport(req('{"event":"android_crash"}'),env,ctx,c)).status,503);assert.equal((await clientReport(req('{"event":"android_crash"}'),env,ctx,c)).status,503);assert.equal(calls,2)} finally {globalThis.fetch=old}
});
test('video stage is allowlisted, separated for throttling, and cannot contain user data',async()=>{
 const c=cache(),ctx={waitUntil:()=>{}},sent=[],old=globalThis.fetch;
 globalThis.fetch=async (url,options)=>{sent.push(JSON.parse(options.body));return new Response('',{status:200})};
 try {
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","version":"0.3.0","stage":"login"}'),env,ctx,c)).status,202);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","stage":"login"}'),env,ctx,c)).status,429);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","stage":"quality"}'),env,ctx,c)).status,202);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","stage":"https://example.com/video"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"android_crash","stage":"login"}'),env,ctx,c)).status,400);
  assert.deepEqual(sent.map(x=>x.metadata.stage),['login','quality']);
  assert.ok(!JSON.stringify(sent).includes('192.0.2.1'));
 } finally {globalThis.fetch=old}
});
