import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';
import landing from '../landing-page.mjs';
import fs from 'node:fs';
const request=method=>new Request('https://cinvo.example/unduh/cinvo-beta-arm64.apk',{method});
test('landing is synchronized and has honest beta download',()=>{
 assert.equal(landing,fs.readFileSync(new URL('../landing.html',import.meta.url),'utf8'));
 assert.match(landing,/\/unduh\/cinvo-beta-arm64\.apk/);assert.match(landing,/APK beta bertanda tangan/);
 assert.match(landing,/prefers-reduced-motion/);assert.match(landing,/film-track/);
});
test('APK route is explicit and fails safely without storage',async()=>{
 assert.equal((await worker.fetch(request('GET'),{},{})).status,503);
 const response=await worker.fetch(request('POST'),{},{});assert.equal(response.status,405);assert.equal(response.headers.get('allow'),'GET, HEAD');
});
test('APK route streams only the configured beta object and supports HEAD',async()=>{
 const keys=[];const bucket={get:async key=>{keys.push(key);return {size:3,body:new Blob(['apk']).stream()}},head:async key=>{keys.push(key);return {size:3}}};
 const get=await worker.fetch(request('GET'),{CINVO_APK_BUCKET:bucket},{});assert.equal(get.status,200);assert.equal(await get.text(),'apk');assert.equal(get.headers.get('content-type'),'application/vnd.android.package-archive');assert.match(get.headers.get('content-disposition'),/attachment/);
 const head=await worker.fetch(request('HEAD'),{CINVO_APK_BUCKET:bucket},{});assert.equal(head.status,200);assert.equal(head.headers.get('content-length'),'3');assert.equal(await head.text(),'');assert.deepEqual(keys,['updates/stable-github/arm64-v8a/11.apk','updates/stable-github/arm64-v8a/11.apk']);
});
