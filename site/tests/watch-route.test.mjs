import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';

test('old watch route redirects without rendering a web player',async()=>{
 for(const method of ['GET','HEAD']) {
  const response=await worker.fetch(new Request('https://cinvo.example/watch',{method}),{},{});
  assert.equal(response.status,302);assert.equal(response.headers.get('location'),'/');assert.equal(await response.text(),'');
 }
 const post=await worker.fetch(new Request('https://cinvo.example/watch',{method:'POST'}),{},{});
 assert.equal(post.status,405);
});
