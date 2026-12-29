import test from 'node:test';
import assert from 'node:assert/strict';
import {parseReelshortDetail,parseReelshortEpisode} from '../reelshort-reference.mjs';
const bookId='0123456789abcdef01234567',chapterId='chapter123';
const html=d=>`<html><script type="application/json" id="__NEXT_DATA__">${JSON.stringify({props:{pageProps:{data:d}}})}</script></html>`;
test('detail preserves book and chapter identity and does not guess access from paid_start',()=>{
 const result=parseReelshortDetail(html({book_id:bookId,book_title:'A series',paid_start:14,online_base:[{chapter_id:'trailer123',serial_number:0},{chapter_id:chapterId,serial_number:1}]}),bookId);
 assert.equal(result.originalId,bookId);assert.equal(result.paidStart,14);assert.deepEqual(result.episodes,[{number:1,chapterId,locked:null}]);
});
test('episode media must belong to requested book and chapter and source media host',()=>{
 const d={book_id:bookId,chapter_id:chapterId,serial_number:1,video_url:'https://v-mps.crazymaplestudios.com/test/index.m3u8',duration:107};
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:1}).access,'unknown');
 assert.equal(parseReelshortEpisode(html(d),{bookId,chapterId,number:2}).error,'provider_identity_mismatch');
 assert.equal(parseReelshortEpisode(html({...d,video_url:'https://example.com/a.m3u8'}),{bookId,chapterId,number:1}).error,'video_unavailable');
});
test('changed pages and invalid identity fail safely',()=>{
 assert.equal(parseReelshortDetail('<html>challenge</html>',bookId).error,'provider_empty_or_changed');
 assert.equal(parseReelshortEpisode('',{bookId:'bad',chapterId,number:1}).error,'invalid_episode');
});
