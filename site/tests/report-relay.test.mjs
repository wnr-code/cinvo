import {test} from 'node:test';
import assert from 'node:assert/strict';
import {reportServerFailure} from '../report-relay.mjs';
test('no secret or unknown event never sends',async()=>{
 let calls=0;const f=async()=>{calls++;return new Response('',{status:200})};
 assert.equal((await reportServerFailure('netshort_catalog_failure',{},0,f)).sent,false);
 assert.equal((await reportServerFailure('arbitrary-user-text',{LAPORAN_APP_KEY:'test'},0,f)).sent,false);
 assert.equal(calls,0);
});
test('fixed sanitized payload and stable category deduplication key',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push({url,opts});return new Response('',{status:200})};
 const env={LAPORAN_APP_KEY:'test-only'};
 await reportServerFailure('netshort_catalog_failure',env,5000,f);
 await reportServerFailure('netshort_catalog_failure',env,10 * 3600000,f);
 await reportServerFailure('android_caption_failure',env,20000,f,8000,'0.3.0');
 assert.equal(JSON.parse(calls[2].opts.body).app_version,'0.3.0');
 assert.equal(calls[0].url,'https://bug.zevo.biz.id/api/v1/report');
 assert.equal(calls[0].opts.redirect,'manual');
 assert.equal(calls[0].opts.headers['idempotency-key'],calls[1].opts.headers['idempotency-key']);
 const body=JSON.parse(calls[0].opts.body);
 assert.deepEqual(body.metadata,{category:'netshort_catalog_failure'});
 assert.ok(!calls[0].opts.body.includes('test-only'));
});
test('stage is allowlisted and creates separate deduplication keys',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push(opts);return new Response('',{status:200})};const env={LAPORAN_APP_KEY:'test'};
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','login');
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','quality');
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','private-value');
 assert.notEqual(calls[0].headers['idempotency-key'],calls[1].headers['idempotency-key']);
 assert.deepEqual(JSON.parse(calls[0].body).metadata,{category:'android_wetv_video_failure',stage:'login'});
 assert.ok(!calls[2].body.includes('private-value'));
});
test('aggregated reports carry only validated count and time with per-window idempotency',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push(opts);return new Response('',{status:200})};const env={LAPORAN_APP_KEY:'test'};
 const summary={bucket:1800000,count:42,firstAt:1800001,lastAt:1800050};
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','player',summary);
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','player',summary);
 await reportServerFailure('android_wetv_video_failure',env,1,f,8000,'0.3.0','player',{...summary,bucket:2700000});
 assert.equal(calls[0].headers['idempotency-key'],calls[1].headers['idempotency-key']);
 assert.notEqual(calls[0].headers['idempotency-key'],calls[2].headers['idempotency-key']);
 assert.deepEqual(JSON.parse(calls[0].body).metadata,{category:'android_wetv_video_failure',stage:'player',count:42,window_start:1800000});
});
