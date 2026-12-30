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
  const accepted=await clientReport(req('{"event":"android_video_failure"}'),env,ctx,c);
  assert.equal(accepted.status,202);
  assert.match(accepted.headers.get('cache-control'),/max-age=300/);
  await Promise.all(pending);
  assert.equal(JSON.parse(sent.options.body).metadata.category,'android_video_failure');
  assert.equal((await clientReport(req('{"event":"android_video_failure"}'),env,ctx,c)).status,429);
  assert.equal((await clientReport(req('{"event":"android_reelshort_video_failure"}'),env,ctx,cache())).status,202);
  assert.equal((await clientReport(req('{"event":"android_caption_translation_model_failure"}'),env,ctx,cache())).status,202);
  assert.equal((await clientReport(req('{"event":"android_subtitle_track_failure"}'),env,ctx,cache())).status,202);
  assert.equal((await clientReport(req('{"event":"android_crash","url":"secret"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"other"}'),env,ctx,c)).status,400);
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

test('accepts bounded diagnostic fields and rejects sensitive values',async()=>{
 const ctx={waitUntil:()=>{}},c=cache();let sent;const prior=globalThis.fetch;
 globalThis.fetch=async(url,options)=>{sent=JSON.parse(options.body);return new Response('',{status:200})};
 try {
  const response=await clientReport(req(JSON.stringify({event:'android_video_failure',diagnostic:{app_version:'0.2.0',android_api:'35',manufacturer:'Xiaomi',device_model:'Redmi Note 11',provider:'shortmax',phase:'player_error',error_code:'ERROR_CODE_IO_BAD_HTTP_STATUS'}})),env,ctx,c);
  assert.equal(response.status,202);
  assert.equal(sent.metadata.diagnostic.provider,'shortmax');
  assert.equal(sent.metadata.diagnostic.error_code,'ERROR_CODE_IO_BAD_HTTP_STATUS');
  assert.equal((await clientReport(req(JSON.stringify({event:'android_video_failure',diagnostic:{error_code:'https://example.com?token=secret'}})),env,ctx,cache())).status,400);
  assert.equal((await clientReport(req(JSON.stringify({event:'android_video_failure',diagnostic:{unknown:'value'}})),env,ctx,cache())).status,400);
 } finally {globalThis.fetch=prior}
});

test('accepts bounded crash stack frames without accepting arbitrary fields',async()=>{
 const ctx={waitUntil:()=>{}},c=cache();let sent;const prior=globalThis.fetch;
 globalThis.fetch=async(url,options)=>{sent=JSON.parse(options.body);return new Response('',{status:200})};
 try {
  const response=await clientReport(req(JSON.stringify({event:'android_crash',diagnostic:{crash_type:'IllegalStateException',stack_trace:'MainActivity.onCreate:45;PlayerScreen.render:100'}})),env,ctx,c);
  assert.equal(response.status,202);
  assert.equal(sent.metadata.diagnostic.crash_type,'IllegalStateException');
  assert.match(sent.metadata.diagnostic.stack_trace,/MainActivity/);
 } finally {globalThis.fetch=prior}
});
