import {test} from 'node:test';
import assert from 'node:assert/strict';
import {reportServerFailure} from '../report-relay.mjs';
test('no secret or unknown event never sends',async()=>{
 let calls=0;const f=async()=>{calls++;return new Response('',{status:200})};
 assert.equal((await reportServerFailure('netshort_catalog_failure',{},f)).sent,false);
 assert.equal((await reportServerFailure('arbitrary-user-text',{LAPORAN_APP_KEY:'test'},f)).sent,false);
 assert.equal(calls,0);
});
test('maps automatic subtitle translation failures to fixed safe reports',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push({url,opts});return new Response('',{status:200})};
 for (const event of ['android_caption_speech_model_failure','android_caption_speech_recognition_failure','android_caption_translation_model_failure','android_caption_translation_inference_failure','android_caption_translation_empty_result','android_subtitle_track_failure']) await reportServerFailure(event,{LAPORAN_APP_KEY:'test-only'},f);
 assert.equal(calls.length,6);
 assert.deepEqual(calls.map(call=>JSON.parse(call.opts.body).metadata.category),['android_caption_speech_model_failure','android_caption_speech_recognition_failure','android_caption_translation_model_failure','android_caption_translation_inference_failure','android_caption_translation_empty_result','android_subtitle_track_failure']);
});

test('fixed sanitized payload and stable category idempotency key',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push({url,opts});return new Response('',{status:200})};
 const env={LAPORAN_APP_KEY:'test-only'};
 await reportServerFailure('netshort_catalog_failure',env,f);
 await reportServerFailure('netshort_catalog_failure',env,f);
 assert.equal(calls[0].url,'https://bug.zevo.biz.id/api/v1/report');
 assert.equal(calls[0].opts.redirect,'manual');
 assert.equal(calls[0].opts.headers['idempotency-key'],calls[1].opts.headers['idempotency-key']);
 const body=JSON.parse(calls[0].opts.body);
 assert.deepEqual(body.metadata,{category:'netshort_catalog_failure'});
 assert.ok(!calls[0].opts.body.includes('test-only'));
});

test('includes sanitized diagnostic metadata in the relay payload',async()=>{
 let sent;const f=async(url,opts)=>{sent=JSON.parse(opts.body);return new Response('',{status:200})};
 await reportServerFailure('android_video_failure',{LAPORAN_APP_KEY:'test-only'},f,4000,{app_version:'0.2.0',provider:'shortmax',phase:'player_error',error_code:'ERROR_CODE_IO_BAD_HTTP_STATUS'});
 assert.equal(sent.app_version,'0.2.0');
 assert.deepEqual(sent.metadata,{category:'android_video_failure',diagnostic:{app_version:'0.2.0',provider:'shortmax',phase:'player_error',error_code:'ERROR_CODE_IO_BAD_HTTP_STATUS'}});
});

test('maps provider backend failures to distinct safe categories',async()=>{
 const calls=[];const f=async(url,opts)=>{calls.push(JSON.parse(opts.body));return new Response('',{status:200})};
 for(const provider of ['wetv','shortmax','flickreels','reelshort','moboreels','sereal','netshort']) {
  await reportServerFailure('provider_'+provider+'_playback_failure',{LAPORAN_APP_KEY:'test-only'},f,4000,{provider,phase:'playback',error_code:'upstream_http_403',http_status:'403'});
 }
 assert.equal(calls.length,7);
 assert.deepEqual(calls.map(x=>x.metadata.category),['provider_wetv_playback_failure','provider_shortmax_playback_failure','provider_flickreels_playback_failure','provider_reelshort_playback_failure','provider_moboreels_playback_failure','provider_sereal_playback_failure','provider_netshort_playback_failure']);
});
