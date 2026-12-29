import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';

test('player page is available without exposing a media URL',async()=>{
 const response=await worker.fetch(new Request('https://cinvo.example/player'),{},{});const html=await response.text();
 assert.equal(response.status,200);assert.match(response.headers.get('content-type'),/text\/html/);assert.equal(response.headers.get('referrer-policy'),'no-referrer');assert.match(html,/<video id="video" controls playsinline/);assert.match(html,/HLS \/ M3U8/);assert.match(html,/MPEG-DASH \/ MPD/);
});
test('player supports HEAD and refuses mutations',async()=>{
 const head=await worker.fetch(new Request('https://cinvo.example/player',{method:'HEAD'}),{},{});assert.equal(head.status,200);assert.equal(await head.text(),'');
 const post=await worker.fetch(new Request('https://cinvo.example/player',{method:'POST'}),{},{});assert.equal(post.status,405);
});
