import test from 'node:test';
import assert from 'node:assert/strict';
import {parseReelshortDetail,parseReelshortEpisode} from '../reelshort-reference.mjs';
const bookId='0123456789abcdef01234567',chapterId='chapter123';
const html=d=>`<html><script type="application/json" id="__NEXT_DATA__">${JSON.stringify({props:{pageProps:{data:d}}})}</script></html>`;
test('detail derives access from the source paid boundary and keeps paid_start metadata',()=>{
 const result=parseReelshortDetail(html({book_id:bookId,book_title:'A series',special_desc:'<b>Rich</b>&nbsp;summary',paid_start:14,is_paid:1,online_base:[{chapter_id:'trailer123',serial_number:0},{chapter_id:chapterId,serial_number:1},{chapter_id:'chapter14x',serial_number:14}]}),bookId);
 assert.equal(result.originalId,bookId);assert.equal(result.paidStart,14);assert.equal(result.synopsis,'Rich summary');
 assert.deepEqual(result.episodes,[{number:1,chapterId,locked:false},{number:14,chapterId:'chapter14x',locked:true}]);
});
test('a fully free book unlocks every chapter and missing boundaries stay unknown',()=>{
 const free=parseReelshortDetail(html({book_id:bookId,book_title:'A series',is_paid:0,online_base:[{chapter_id:chapterId,serial_number:1}]}),bookId);
 assert.deepEqual(free.episodes,[{number:1,chapterId,locked:false}]);
 const unknown=parseReelshortDetail(html({book_id:bookId,book_title:'A series',online_base:[{chapter_id:chapterId,serial_number:1}]}),bookId);
 assert.deepEqual(unknown.episodes,[{number:1,chapterId,locked:null}]);
});
test('episode media must belong to requested book and chapter and source media host',()=>{
 const d={book_id:bookId,chapter_id:chapterId,serial_number:1,video_url:'https://v-mps.crazymaplestudios.com/test/index.m3u8',duration:107};
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:1}).access,'unknown');
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:1}).format,'hls');
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:2}).error,'provider_identity_mismatch');
 assert.equal(parseReelshortEpisode(html({...d,video_url:'https://example.com/a.m3u8'}),{bookId,chapterId,number:1}).error,'video_unavailable');
});
test('episode page restates the paid boundary for its own chapter',()=>{
 const base={book_id:bookId,chapter_id:chapterId,serial_number:1,video_url:'https://v-mps.crazymaplestudios.com/test/index.m3u8'};
 assert.equal(parseReelshortEpisode(html({...base,is_paid:1,paid_start:2}),{bookId,chapterId,number:1}).access,'free');
 assert.equal(parseReelshortEpisode(html({...base,is_paid:1,paid_start:1}),{bookId,chapterId,number:1}).access,'paid');
 assert.equal(parseReelshortEpisode(html({...base,is_lock:1,paid_start:9}),{bookId,chapterId,number:1}).access,'paid');
 assert.equal(parseReelshortEpisode(html({...base,is_paid:0}),{bookId,chapterId,number:1}).access,'free');
});
test('mp4 media is reported with its format and changed pages fail safely',()=>{
 const d={book_id:bookId,chapter_id:chapterId,serial_number:1,video_url:'https://v-mps.crazymaplestudios.com/vod/abc.mp4'};
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:1}).format,'mp4');
 assert.equal(parseReelshortDetail('<html>challenge</html>',bookId).error,'provider_empty_or_changed');
 assert.equal(parseReelshortEpisode('',{bookId:'bad',chapterId,number:1}).error,'invalid_episode');
});
test('explicit chapter lock overrides a book marked free',()=>{
 const r=parseReelshortDetail(html({book_id:bookId,book_title:'A series',is_paid:0,online_base:[{chapter_id:chapterId,serial_number:1,is_lock:1}]}),bookId);
 assert.equal(r.episodes[0].locked,true);
});

test('sorts source episodes, rejects duplicates, and flags incomplete source lists',()=>{
 const html='<script id="__NEXT_DATA__">'+JSON.stringify({props:{pageProps:{data:{book_id:'0123456789abcdef01234567',book_title:'Series',total:4,online_base:[{chapter_id:'chapter002',serial_number:2},{chapter_id:'chapter001',serial_number:1},{chapter_id:'chapter003',serial_number:2}]}}}})+'</script>';
 const result=parseReelshortDetail(html,'0123456789abcdef01234567');
 assert.deepEqual(result.episodes.map(x=>x.number),[1,2]);assert.equal(result.episodesComplete,false);
});
