import test from 'node:test';
import assert from 'node:assert/strict';
import {parseReelshortHome,getReelshortCatalog} from '../reelshort-catalog.mjs';
import worker from '../worker.mjs';
const id='6b100def3a48d7acc1079888';
const wrap=value=>JSON.stringify({props:{pageProps:{fallback:{'/api/ms/hall/webInfo':value}}}});
test('maps public records and keeps provider identity separate',()=>{
 const r=parseReelshortHome(wrap({cards:[{book_id:id,book_title:'Story',book_pic:'https://v-img.crazymaplestudios.com/a.jpg',chapter_count:25},{book_id:id,book_title:'Story',chapter_count:25},{book_id:'fake',book_title:'Bad'}]}));
 assert.equal(r.provider,'reelshort');assert.equal(r.items.length,1);assert.equal(r.items[0].originalId,id);assert.equal(r.items[0].episodeCount,25);
});
test('does not walk media payload and refuses untrusted cover host',()=>{
 const r=parseReelshortHome(wrap({cards:[{book_id:id,book_title:'Story',book_pic:'https://evil.example/a.jpg',start_play:{book_id:'aaaaaaaaaaaaaaaaaaaaaaaa',book_title:'Hidden'}}]}));
 assert.equal(r.items.length,1);assert.equal('coverUrl' in r.items[0],false);
});
test('fails closed for absent metadata and external redirects',async()=>{
 assert.equal(parseReelshortHome('{}').error,'provider_empty_or_changed');
 const r=await getReelshortCatalog(async()=>new Response(null,{status:302,headers:{location:'https://example.com/'}}));assert.equal(r.error,'provider_redirect_external');
});
class FakeRewriter{
 on(selector,handler){this.selector=selector;this.handler=handler;return this}
 transform(response){
  const done=(async()=>{const page=await response.text();const m=page.match(/<script[^>]*id="__NEXT_DATA__"[^>]*>([\s\S]*?)<\/script>/i);if(m&&this.handler)this.handler.text({text:m[1]})})();
  return {arrayBuffer:()=>done.then(()=>new ArrayBuffer(0))};
 }
}
const home=()=>new Response('<html><script type="application/json" id="__NEXT_DATA__">'+wrap({cards:[{book_id:id,book_title:'Story',chapter_count:9}]})+'</script></html>');
test('localized catalogs link each title to its source movie path',async()=>{
 for (const [language,expectedFetch,expectedSource] of [['en','https://www.reelshort.com/','https://www.reelshort.com/movie/'+id],['id','https://www.reelshort.com/id/','https://www.reelshort.com/id/movie/'+id]]) {
  const seen=[];
  const result=await getReelshortCatalog(async url=>{seen.push(url);return home()},FakeRewriter,language);
  assert.equal(result.error,undefined);
  assert.equal(seen[0],expectedFetch);
  assert.equal(result.items.length,1);assert.equal(result.items[0].sourceUrl,expectedSource);
 }
});
test('fallback snapshots contain only validated title metadata, not stream or lock claims',async()=>{
 for(const language of ['id','en']){
  const rows=(await import('../reelshort-snapshot-'+language+'.mjs')).default;
  assert.ok(rows.length>0);assert.equal(new Set(rows.map(x=>x.originalId)).size,rows.length);
  for(const item of rows){assert.equal(item.provider,'reelshort');assert.match(item.originalId,/^[0-9a-f]{24}$/i);assert.match(item.sourceUrl,/^https:\/\/www\.reelshort\.com\/(id\/)?movie\/[0-9a-f]{24}$/i);assert.equal('url' in item,false);assert.equal('locked' in item,false)}
 }
});
test('a blocked source is named as such, not treated as an outage',async()=>{
 const blocked=await getReelshortCatalog(async()=>new Response('Request blocked',{status:403}),FakeRewriter,'en');
 assert.deepEqual({error:blocked.error,upstreamStatus:blocked.upstreamStatus},{error:'source_refused',upstreamStatus:403});
 const down=await getReelshortCatalog(async()=>new Response(null,{status:503}),FakeRewriter,'en');
 assert.equal(down.error,'provider_unavailable');assert.equal('upstreamStatus' in down,false);
 const throttled=await getReelshortCatalog(async()=>new Response(null,{status:429}),FakeRewriter,'en');
 assert.equal(throttled.error,'source_refused');assert.equal(throttled.upstreamStatus,429);
});
test('worker catalog names the refusal when falling back to the snapshot',async()=>{
 const old=globalThis.fetch;
 globalThis.fetch=async()=>new Response('Request blocked',{status:403});
 try{
  const response=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/catalog?lang=en'),{},{});
  assert.equal(response.status,200);
  const body=await response.json();
  assert.equal(body.catalogSource,'snapshot');
  assert.equal(body.fallbackReason,'source_refused');
  assert.equal(body.upstreamStatus,403);
  assert.ok(body.items.length>0);
 }finally{globalThis.fetch=old}
});

test('accepts official image-only alternate CDN and rejects media paths',()=>{
 const result=parseReelshortHome(wrap({cards:[{book_id:id,book_title:'Poster',book_pic:'https://v-mps.crazymaplestudios.com/images/poster.jpg'},{book_id:'aaaaaaaaaaaaaaaaaaaaaaaa',book_title:'Not a poster',book_pic:'https://v-mps.crazymaplestudios.com/vod/video.m3u8'}]}));
 assert.equal(result.items.find(x=>x.originalId===id).coverUrl,'https://v-mps.crazymaplestudios.com/images/poster.jpg');
 assert.equal(result.items.find(x=>x.originalId==='aaaaaaaaaaaaaaaaaaaaaaaa').coverUrl,undefined);
});
