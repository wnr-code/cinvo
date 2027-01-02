import test from 'node:test';import assert from 'node:assert/strict';import worker from '../worker.mjs';
const root='https://cinvo.example/api/v1/updates/android/beta-debug/arm64-v8a';
const manifest={enabled:true,versionCode:4,versionName:'0.3.2',sha256:'a'.repeat(64),size:3,notes:'Perbaikan'};
function bucket(data=manifest){return {get:async key=>key.endsWith('/latest.json')?{size:100,text:async()=>JSON.stringify(data)}:key.endsWith('/4.apk')?{size:3,body:new Blob(['apk']).stream()}:null,head:async key=>key.endsWith('/4.apk')?{size:3}:null}}
test('update metadata is disabled when no publication has been configured',async()=>{const r=await worker.fetch(new Request(root),{},{});assert.equal(r.status,200);assert.deepEqual(await r.json(),{available:false})});
test('update metadata validates content and constructs a fixed same-origin path',async()=>{const env={CINVO_APK_BUCKET:bucket()};let r=await worker.fetch(new Request(root),env,{});let data=await r.json();assert.equal(data.available,true);assert.equal(data.policyReady,true);assert.equal(data.downloadPath,'/api/v1/updates/android/beta-debug/arm64-v8a/4/apk');assert.equal(data.versionCode,4);for(const bad of [{...manifest,enabled:false},{...manifest,sha256:'x'}, {...manifest,size:999999999}, {...manifest,versionCode:-1}]){r=await worker.fetch(new Request(root),{CINVO_APK_BUCKET:bucket(bad)},{});assert.deepEqual(await r.json(),{available:false})}});
test('downloads only a valid, versioned, channel-scoped object',async()=>{const env={CINVO_APK_BUCKET:bucket()};let r=await worker.fetch(new Request(root+'/4/apk'),env,{});assert.equal(r.status,200);assert.equal(await r.text(),'apk');r=await worker.fetch(new Request(root+'/4/apk',{method:'HEAD'}),env,{});assert.equal(r.headers.get('content-length'),'3');r=await worker.fetch(new Request(root+'/6/apk'),env,{});assert.equal(r.status,404);r=await worker.fetch(new Request(root,{method:'POST'}),env,{});assert.equal(r.status,405)});

test('GitHub signing cohort is separate from the previously published stable cohort',async()=>{const seen=[];const env={CINVO_APK_BUCKET:{get:async key=>{seen.push(key);return {size:100,text:async()=>JSON.stringify(manifest)}}}};const r=await worker.fetch(new Request('https://cinvo.example/api/v1/updates/android/stable-github/arm64-v8a'),env,{});const data=await r.json();assert.equal(data.available,true);assert.equal(data.downloadPath,'/api/v1/updates/android/stable-github/arm64-v8a/4/apk');assert.deepEqual(seen,['updates/stable-github/arm64-v8a/latest.json']);});

test('required update is opt-in, and only literal true enables it',async()=>{
 for(const [value,expected] of [[undefined,false],[false,false],[true,true],['true',false]]) {
  const data={...manifest};if(value!==undefined)data.required=value;
  const r=await worker.fetch(new Request(root),{CINVO_APK_BUCKET:bucket(data)},{});
  assert.equal((await r.json()).required,expected);
 }
});
