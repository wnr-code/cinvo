import test from 'node:test';
import assert from 'node:assert/strict';
import {getReelshortDetail,getReelshortPlayback} from '../reelshort-detail.mjs';
import worker from '../worker.mjs';
const bookId='0123456789abcdef01234567',chapter1='chapt00001',chapter2='chapt00002';
const page=(d,script=false)=>new Response(`<html><script type="application/json" id="__NEXT_DATA__">${JSON.stringify({props:{pageProps:{data:d}}})}</script></html>`);
const bookData=({paidStart=2,isPaid=1}={})=>({book_id:bookId,book_title:'After Secrets',special_desc:'A story',paid_start:paidStart,is_paid:isPaid,online_base:[{chapter_id:chapter1,serial_number:1},{chapter_id:chapter2,serial_number:2}]});
const episodeData=(chapterId,number,{paidStart=2,isPaid=1,isLock=0,video='https://v-mps.crazymaplestudios.com/vod-1/a-b-c.m3u8'}={})=>({book_id:bookId,chapter_id:chapterId,serial_number:number,video_url:video,duration:99,paid_start:paidStart,is_paid:isPaid,is_lock:isLock});
function fetcher(responses){
 const seen=[];
 const f=async url=>{seen.push(url);const hit=responses.find(([pattern])=>url===pattern);if(!hit)throw Error('unexpected fetch '+url);return hit[1]()};
 f.seen=seen;return f;
}
test('detail maps chapter ids onto episode identities with source-derived access',async()=>{
 const f=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>page(bookData())]]);
 const result=await getReelshortDetail('/movie/'+bookId,f);
 assert.equal(result.provider,'reelshort');assert.equal(result.originalId,bookId);assert.equal(result.title,'After Secrets');assert.equal(result.paidStart,2);
 assert.deepEqual(result.episodes,[{originalId:chapter1,number:1,locked:false},{originalId:chapter2,number:2,locked:true}]);
});
test('playback serves a free chapter from the official episode page',async()=>{
 const f=fetcher([
  ['https://www.reelshort.com/movie/'+bookId,()=>page(bookData())],
  ['https://www.reelshort.com/episodes/episode-1-show-'+bookId+'-'+chapter1,()=>page(episodeData(chapter1,1))],
 ]);
 const result=await getReelshortPlayback('/movie/'+bookId,1,f);
 assert.deepEqual(result,{provider:'reelshort',originalId:bookId,episodeId:chapter1,number:1,url:'https://v-mps.crazymaplestudios.com/vod-1/a-b-c.m3u8',format:'hls',duration:99});
});
test('paid and unknown chapters never receive the episode page or a stream',async()=>{
 const paid=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>page(bookData())]]);
 assert.equal((await getReelshortPlayback('/movie/'+bookId,2,paid)).error,'source_locked');
 assert.equal(paid.seen.length,1);
 const unknown=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>page(bookData({paidStart:null,isPaid:null}))]]);
 const result=await getReelshortPlayback('/movie/'+bookId,1,unknown);
 assert.equal(result.error,'access_unknown');assert.equal(unknown.seen.length,1);
});
test('a stream URL found on a paid episode page is never treated as entitlement',async()=>{
 // The book page says fully free, but the official episode page itself restates
 // the paid boundary; the leaked URL must not be served.
 const f=fetcher([
  ['https://www.reelshort.com/movie/'+bookId,()=>page(bookData({paidStart:null,isPaid:0}))],
  ['https://www.reelshort.com/episodes/episode-1-show-'+bookId+'-'+chapter1,()=>page(episodeData(chapter1,1,{isPaid:1,paidStart:1}))],
 ]);
 assert.equal((await getReelshortPlayback('/movie/'+bookId,1,f)).error,'source_locked');
});
test('untrusted media hosts and unknown formats are refused',async()=>{
 const host=fetcher([
  ['https://www.reelshort.com/movie/'+bookId,()=>page(bookData())],
  ['https://www.reelshort.com/episodes/episode-1-show-'+bookId+'-'+chapter1,()=>page(episodeData(chapter1,1,{video:'https://evil.example/a.m3u8'}))],
 ]);
 assert.equal((await getReelshortPlayback('/movie/'+bookId,1,host)).error,'video_unavailable');
 const format=fetcher([
  ['https://www.reelshort.com/movie/'+bookId,()=>page(bookData())],
  ['https://www.reelshort.com/episodes/episode-1-show-'+bookId+'-'+chapter1,()=>page(episodeData(chapter1,1,{video:'https://v-mps.crazymaplestudios.com/vod/segment.ts'}))],
 ]);
 assert.equal((await getReelshortPlayback('/movie/'+bookId,1,format)).error,'video_unavailable');
});
test('invalid paths and episodes fail without upstream requests',async()=>{
 const f=async()=>{throw Error('unexpected')};
 assert.equal((await getReelshortDetail('https://evil.example/movie/x',f)).error,'invalid_path');
 assert.equal((await getReelshortPlayback('/movie/'+bookId,0,f)).error,'invalid_episode');
 assert.equal((await getReelshortPlayback('/movie/notahex',1,f)).error,'invalid_path');
});
test('worker routes map reelshort access states to status codes',async()=>{
 const old=globalThis.fetch;
 globalThis.fetch=async url=>{
  if(url==='https://www.reelshort.com/movie/'+bookId)return page(bookData());
  if(url==='https://www.reelshort.com/episodes/episode-1-show-'+bookId+'-'+chapter1)return page(episodeData(chapter1,1));
  throw Error('unexpected '+url);
 };
 try {
  const ok=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/playback?path=%2Fmovie%2F'+bookId+'&episode=1'),{},{});
  assert.equal(ok.status,200);
  const body=await ok.json();assert.equal(body.provider,'reelshort');assert.equal(body.format,'hls');
  const paid=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/playback?path=%2Fmovie%2F'+bookId+'&episode=2'),{},{});
  assert.equal(paid.status,403);assert.equal((await paid.json()).error,'source_locked');
  const invalid=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/detail?path=not-a-path'),{},{});
  assert.equal(invalid.status,400);
  const detailOk=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/detail?path=%2Fmovie%2F'+bookId),{},{});
  assert.equal(detailOk.status,200);
  const detailBody=await detailOk.json();
  assert.equal(detailBody.provider,'reelshort');assert.deepEqual(detailBody.episodes[0],{originalId:chapter1,number:1,locked:false});
 } finally {globalThis.fetch=old}
});
test('chapter-level locked flag prevents a media request even when book is free',async()=>{
 const f=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>page({...bookData({isPaid:0}),online_base:[{chapter_id:chapter1,serial_number:1,is_lock:1}]})]]);
 assert.equal((await getReelshortPlayback('/movie/'+bookId,1,f)).error,'source_locked');assert.equal(f.seen.length,1);
});
test('upstream refusals are reported distinctly from outages',async()=>{
 const refused=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>new Response('Request blocked',{status:403})]]);
 const detail=await getReelshortDetail('/movie/'+bookId,refused);
 assert.deepEqual({error:detail.error,upstreamStatus:detail.upstreamStatus},{error:'source_refused',upstreamStatus:403});
 const down=fetcher([['https://www.reelshort.com/movie/'+bookId,()=>new Response('boom',{status:500})]]);
 const outage=await getReelshortDetail('/movie/'+bookId,down);
 assert.equal(outage.error,'provider_unavailable');assert.equal('upstreamStatus' in outage,false);
 const unreachable=async()=>{throw Error('network')};
 assert.equal((await getReelshortDetail('/movie/'+bookId,unreachable)).error,'provider_unavailable');
});
test('worker relays the honest refusal cause instead of masking it',async()=>{
 const old=globalThis.fetch;
 globalThis.fetch=async()=>new Response('Request blocked',{status:403});
 try{
  const playback=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/playback?path=%2Fmovie%2F'+bookId+'&episode=1'),{},{});
  assert.equal(playback.status,503);
  const body=await playback.json();
  assert.deepEqual({error:body.error,upstreamStatus:body.upstreamStatus},{error:'source_refused',upstreamStatus:403});
  const detail=await worker.fetch(new Request('https://cinvo.example/api/v1/providers/reelshort/detail?path=%2Fmovie%2F'+bookId),{},{});
  assert.equal(detail.status,503);
  assert.equal((await detail.json()).error,'source_refused');
 }finally{globalThis.fetch=old}
});
