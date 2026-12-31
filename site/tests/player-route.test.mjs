import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';

test('website presents the Android landing page without a web player',async()=>{
 const response=await worker.fetch(new Request('https://cinvo.example/'),{},{});
 const html=await response.text();
 assert.equal(response.status,200);
 assert.match(html,/Short Drama Gratis/);
 assert.match(html,/APK BETA/);
 assert.doesNotMatch(html,/<video\b/i);
 assert.match(html,/href="\/donasi"/);
});
test('old player route redirects and does not accept mutation',async()=>{
 const get=await worker.fetch(new Request('https://cinvo.example/player'),{},{});
 assert.equal(get.status,302);assert.equal(get.headers.get('location'),'/');
 const post=await worker.fetch(new Request('https://cinvo.example/player',{method:'POST'}),{},{});
 assert.equal(post.status,405);
});
