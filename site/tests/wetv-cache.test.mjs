import {test} from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';

test('WeTV cache is isolated by language and ignores unrelated parameters',async()=>{
 const originalCaches=globalThis.caches,originalRewriter=globalThis.HTMLRewriter;
 const stored=new Map(),keys=[],pending=[];
 globalThis.HTMLRewriter=undefined;
 globalThis.caches={default:{
  async match(key){return stored.get(key.url)?.clone()},
  async put(key,value){keys.push(key.url);stored.set(key.url,value.clone())}
 }};
 const ctx={waitUntil(promise){pending.push(promise)}};
 try {
  const id=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/wetv/catalog?lang=id&release=99'),{},ctx);
  assert.equal(id.status,200);assert.equal((await id.json()).catalogSource,'snapshot');await Promise.all(pending.splice(0));
  const cached=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/wetv/catalog?lang=id&other=123'),{},ctx);
  assert.equal(cached.status,200);assert.equal(keys.length,1);
  const en=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/wetv/catalog?lang=en'),{},ctx);
  assert.match((await en.json()).items[0].sourceUrl,/\/en\/play\//);await Promise.all(pending.splice(0));
  assert.equal(keys.length,2);assert.match(keys[0],/\?lang=id$/);assert.match(keys[1],/\?lang=en$/);
 } finally {if(originalCaches===undefined)delete globalThis.caches;else globalThis.caches=originalCaches;if(originalRewriter===undefined)delete globalThis.HTMLRewriter;else globalThis.HTMLRewriter=originalRewriter}
});
