import {test} from 'node:test';
import assert from 'node:assert/strict';
import {webcrypto} from 'node:crypto';
import {clientReport} from '../client-report.mjs';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
function db(){const rows=new Map();return {rows,prepare(sql){return {bind(...v){return {async run(){assert.match(sql,/INSERT INTO cinvo_report_buckets/);const key=v.slice(0,4).join('|');rows.set(key,(rows.get(key)||0)+1)}}}}}}}
function req(body,headers={}) {return new Request('https://cinvo.zevo.biz.id/api/v1/client-report',{method:'POST',headers:{'content-type':'application/json','CF-Connecting-IP':'192.0.2.1',...headers},body})}
function cache(){const data=new Map();return {match:async r=>data.get(r.url),put:async (r,v)=>data.set(r.url,v)}}
test('aggregates crash, video and image reports without identifiers',async()=>{
 const store=db(),env={LAPORAN_APP_KEY:'secret',DONATION_DB:store},c=cache(),ctx={waitUntil:()=>{}};let calls=0;const old=globalThis.fetch;globalThis.fetch=async()=>{calls++;return new Response('',{status:200})};
 try {
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","version":"0.3.0","stage":"login"}'),env,ctx,c)).status,202);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","version":"0.3.0","stage":"login"}'),env,ctx,c)).status,429);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","version":"0.3.0","stage":"login"}',{'CF-Connecting-IP':'192.0.2.2'}),env,ctx,c)).status,202);
  assert.equal([...store.rows.values()][0],2);assert.equal(calls,0);
  assert.ok(!JSON.stringify([...store.rows]).includes('192.0.2'));
  assert.equal((await clientReport(req('{"event":"android_crash","url":"secret"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"android_wetv_video_failure","stage":"https://example.com"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"android_crash","stage":"login"}'),env,ctx,c)).status,400);
  assert.equal((await clientReport(req('{"event":"android_video_failure"}'),{LAPORAN_APP_KEY:'secret'},ctx,cache())).status,503);
 } finally {globalThis.fetch=old}
});
test('subtitle and caption events aggregate and retry when storage is unavailable',async()=>{
 const store=db(),env={LAPORAN_APP_KEY:'secret',DONATION_DB:store},c=cache(),ctx={waitUntil:()=>{}};
 assert.equal((await clientReport(req('{"event":"android_caption_failure"}'),env,ctx,c)).status,202);
 assert.equal((await clientReport(req('{"event":"android_subtitle_track_failure"}'),env,ctx,c)).status,202);
 const broken={prepare(){throw Error('unavailable')}};
 assert.equal((await clientReport(req('{"event":"android_caption_failure"}'),{LAPORAN_APP_KEY:'secret',DONATION_DB:broken},ctx,cache())).status,503);
});
test('rejects missing limiter, missing IP, oversized payload and foreign origin',async()=>{
 const env={LAPORAN_APP_KEY:'secret',DONATION_DB:db()},ctx={waitUntil:()=>{}};
 assert.equal((await clientReport(req('{"event":"android_crash"}'),env,ctx,null)).status,503);
 assert.equal((await clientReport(new Request('https://cinvo.zevo.biz.id/api/v1/client-report',{method:'POST',headers:{'content-type':'application/json'},body:'{}'}),env,ctx,cache())).status,403);
 assert.equal((await clientReport(req('x'.repeat(129)),env,ctx,cache())).status,413);
 assert.equal((await clientReport(req('{"event":"android_crash"}',{origin:'https://evil.example'}),env,ctx,cache())).status,403);
});
