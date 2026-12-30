import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker.mjs';
const bookId='0123456789abcdef01234567', chapter1='chapt00001';
const nextData=obj=>'<html><script type="application/json" id="__NEXT_DATA__">'+JSON.stringify(obj)+'</script></html>';
const bookPage=nextData({props:{pageProps:{data:{book_id:bookId,book_title:'After Secrets',special_desc:'A story',paid_start:2,is_paid:1,online_base:[{chapter_id:chapter1,serial_number:1}]}}}});
const episodePage=(over={})=>nextData({props:{pageProps:{data:{book_id:bookId,chapter_id:chapter1,serial_number:1,video_url:'https://v-mps.crazymaplestudios.com/vod-1/a-b-c.m3u8',duration:99,paid_start:2,is_paid:1,is_lock:0,...over}}}});
const homePage=nextData({props:{pageProps:{fallback:{'/api/ms/hall/webInfo':{cards:[{book_id:bookId,book_title:'Story',chapter_count:9}]}}}}});
const episodePath='/episodes/episode-1-show-'+bookId+'-'+chapter1;
const post=(body,headers={})=>new Request('https://cinvo.example/api/v1/providers/reelshort/parse',{method:'POST',headers:{'content-type':'application/json',...headers},body:typeof body==='string'?body:JSON.stringify(body)});

test('parses a client-fetched book page into episode identities',async()=>{
 const r=await worker.fetch(post({kind:'book',path:'/movie/'+bookId,html:bookPage}),{},{});
 assert.equal(r.status,200);
 assert.equal(r.headers.get('cache-control'),'no-store');
 const b=await r.json();
 assert.equal(b.provider,'reelshort');assert.equal(b.originalId,bookId);assert.equal(b.title,'After Secrets');
 assert.deepEqual(b.episodes,[{originalId:chapter1,number:1,locked:false}]);
});
test('rejects a page whose identity does not match the requested path',async()=>{
 const other=nextData({props:{pageProps:{data:{book_id:'ffffffffffffffffffffffff',book_title:'Other',online_base:[{chapter_id:chapter1,serial_number:1}]}}}});
 const r=await worker.fetch(post({kind:'book',path:'/movie/'+bookId,html:other}),{},{});
 assert.equal(r.status,503);assert.equal((await r.json()).error,'provider_empty_or_changed');
});
test('serves a free episode and keeps the restated paid boundary',async()=>{
 const ok=await worker.fetch(post({kind:'episode',path:episodePath,html:episodePage()}),{},{});
 assert.equal(ok.status,200);
 const media=await ok.json();
 assert.deepEqual({provider:media.provider,originalId:media.originalId,episodeId:media.episodeId,number:media.number,url:media.url,format:media.format,duration:media.duration},
  {provider:'reelshort',originalId:bookId,episodeId:chapter1,number:1,url:'https://v-mps.crazymaplestudios.com/vod-1/a-b-c.m3u8',format:'hls',duration:99});
 // The episode page restates the paid boundary; a leaked stream URL is not entitlement.
 const paid=await worker.fetch(post({kind:'episode',path:episodePath,html:episodePage({is_paid:1,paid_start:1})}),{},{});
 assert.equal(paid.status,403);assert.equal((await paid.json()).error,'source_locked');
 const foreign=await worker.fetch(post({kind:'episode',path:episodePath,html:episodePage({book_id:'ffffffffffffffffffffffff'})}),{},{});
 assert.equal(foreign.status,503);assert.equal((await foreign.json()).error,'provider_empty_or_changed');
});
test('parses a client-fetched homepage into catalog items with source links',async()=>{
 for (const [path,expected] of [['/','https://www.reelshort.com/movie/'+bookId],['/id/','https://www.reelshort.com/id/movie/'+bookId]]) {
  const r=await worker.fetch(post({kind:'home',path,html:homePage}),{},{});
  assert.equal(r.status,200);
  const b=await r.json();
  assert.equal(b.provider,'reelshort');assert.equal(b.items.length,1);assert.equal(b.items[0].sourceUrl,expected);
 }
});
test('rejects malformed requests before any parsing',async()=>{
 const wrongMethod=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/parse',{method:'GET'}),{},{});
 assert.equal(wrongMethod.status,405);
 const wrongType=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/parse',{method:'POST',headers:{'content-type':'text/plain'},body:'x'}),{},{});
 assert.equal(wrongType.status,415);
 const badJson=await worker.fetch(post('{not json'),{},{});
 assert.equal(badJson.status,400);assert.equal((await badJson.json()).error,'invalid_request');
 const badKind=await worker.fetch(post({kind:'other',path:'/',html:'x'}),{},{});
 assert.equal(badKind.status,400);assert.equal((await badKind.json()).error,'invalid_request');
 const badPath=await worker.fetch(post({kind:'book',path:'https://evil.example/movie/x',html:bookPage}),{},{});
 assert.equal(badPath.status,400);assert.equal((await badPath.json()).error,'invalid_path');
 const noHtml=await worker.fetch(post({kind:'book',path:'/movie/'+bookId}),{},{});
 assert.equal(noHtml.status,400);
 const tooLarge=await worker.fetch(post({kind:'book',path:'/movie/'+bookId,html:'x'.repeat(2_000_001)}),{},{});
 assert.equal(tooLarge.status,413);assert.equal((await tooLarge.json()).error,'request_too_large');
 const noScript=await worker.fetch(post({kind:'home',path:'/',html:'<html>plain</html>'}),{},{});
 assert.equal(noScript.status,503);assert.equal((await noScript.json()).error,'provider_empty_or_changed');
});
