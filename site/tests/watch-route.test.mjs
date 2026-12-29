import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';
test('vertical watch page is served without substituting a video',async()=>{
 const response=await worker.fetch(new Request('https://cinvo.example/watch'),{},{});const html=await response.text();assert.equal(response.status,200);assert.match(response.headers.get('content-type'),/text\/html/);assert.match(html,/aspect-ratio:9\/16/);assert.match(html,/<video id="video" controls playsinline crossorigin="anonymous" hidden>/);assert.match(html,/Video belum tersedia/);assert.match(html,/id="fullscreen"/);assert.match(html,/requestFullscreen/);assert.match(html,/id="episode-drawer"/);assert.match(html,/id="episode-toggle"/);assert.match(html,/aria-expanded="false"/);assert.match(html,/Tekan tombol putar pada video/);assert.match(html,/video\.play\(\)\.catch/);
});
test('watch route supports HEAD and does not accept POST',async()=>{
 const head=await worker.fetch(new Request('https://cinvo.example/watch',{method:'HEAD'}),{},{});assert.equal(head.status,200);assert.equal(await head.text(),'');const post=await worker.fetch(new Request('https://cinvo.example/watch',{method:'POST'}),{},{});assert.equal(post.status,405);
});
