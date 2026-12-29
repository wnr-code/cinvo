import {test} from 'node:test';
import assert from 'node:assert/strict';
import {shortmaxSnapshotFor,mergeShortmaxCatalog} from '../shortmax-catalog.mjs';
import {shortmaxSnapshotDetail} from '../shortmax-snapshot-detail.mjs';
test('full supplied snapshots retain distinct provider identities and no playback data',()=>{
 for(const [lang,count] of [['id',931],['en',7375]]){
  const rows=shortmaxSnapshotFor(lang),merged=mergeShortmaxCatalog({error:'unavailable'},rows,lang);
  assert.equal(rows.length,count);assert.equal(merged.items.length,count);
  assert.equal(new Set(merged.items.map(x=>x.originalId)).size,count);
  for(const x of merged.items){assert.equal(x.provider,'shortmax');assert.deepEqual(Object.keys(x).sort(),['coverUrl','originalId','provider','sourceUrl','title'].sort())}
 }
});
test('live source wins and malformed, foreign or cross-language entries are ignored',()=>{
 const snapshot=shortmaxSnapshotFor('id').slice(0,2),live={...snapshot[0],title:'LIVE',coverUrl:'https://example.com/test'};
 const invalid=[{...snapshot[1],sourceUrl:'https://evil.test/id/drama/a-123'},{...snapshot[1],provider:'netshort'}];
 const merged=mergeShortmaxCatalog({provider:'shortmax',items:[live,...invalid]},snapshot,'id');
 assert.equal(merged.items.length,2);assert.equal(merged.items[0].title,'LIVE');assert.equal(merged.items[0].coverUrl,snapshot[0].coverUrl);
 assert.equal(mergeShortmaxCatalog(null,shortmaxSnapshotFor('en').slice(0,10),'id').items.length,0);
});
test('archived episode numbers never grant access or carry playback URLs',()=>{
 for(const lang of ['id','en']){
  const first=shortmaxSnapshotFor(lang)[0],path=new URL(first.sourceUrl).pathname,result=shortmaxSnapshotDetail(path);
  assert.equal(result.originalId,first.originalId);assert.ok(result.episodes.length>0);
  assert.ok(result.episodes.every(x=>x.locked===null && x.originalId===null && Object.keys(x).length===3));
  assert.equal(shortmaxSnapshotDetail(path+'?x=1'),null);assert.equal(shortmaxSnapshotDetail(path.replace(/-[0-9]+$/,'-000000')),null);
 }
 assert.equal(shortmaxSnapshotDetail('https://evil.test/id/drama/a-1'),null);
});
test('worker fallback returns full catalog and unknown episode access when upstream fails',async()=>{
 const {default:worker}=await import('../worker.mjs');const old=globalThis.fetch;
 globalThis.fetch=async()=>new Response(null,{status:503});
 try {
  for(const [lang,count] of [['id',931],['en',7375]]){
   const res=await worker.fetch(new Request('https://cinvo.test/api/v1/providers/shortmax/catalog?lang='+lang),{},{});
   const data=await res.json();assert.equal(res.status,200);assert.equal(data.items.length,count);assert.equal(data.catalogSource,'snapshot');
   const path=new URL(data.items[0].sourceUrl).pathname;
   const detail=await worker.fetch(new Request('https://cinvo.test/api/v1/providers/shortmax/detail?'+new URLSearchParams({path})),{},{});const value=await detail.json();
   assert.equal(detail.status,200);assert.equal(value.catalogSource,'snapshot');assert.ok(value.episodes.length>0);assert.ok(value.episodes.every(x=>x.locked===null));assert.equal(detail.headers.get('Cache-Control'),'no-store');
  }
 } finally {globalThis.fetch=old}
});
