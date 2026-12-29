import test from 'node:test';
import assert from 'node:assert/strict';
import {parseNetshortDetail, getNetshortDetail} from '../netshort-detail.mjs';
const makeHtml = obj => '<script>self.__next_f.push('+JSON.stringify([1,'6:["$",{"shortPlayDetailVo":'+JSON.stringify(obj)+'}]'])+')</script>';
const sample = {shortPlayId:'123',shortPlayName:'A "story"',shotIntroduce:'Synopsis',videoEpisodeInfos:[{episodeId:'101',episodeNo:1,isLock:false},{episodeId:'102',episodeNo:2,isLock:true}]};
test('parses scoped detail and preserves locked state',()=>{
 const result=parseNetshortDetail(makeHtml(sample),'123');assert.equal(result.title,'A "story"');assert.deepEqual(result.episodes,[{originalId:'101',number:1,locked:false},{originalId:'102',number:2,locked:true}]);assert.equal(parseNetshortDetail(makeHtml(sample),'124'),null);
});
test('invalid path and off-origin redirects are rejected',async()=>{
 let called=false;assert.equal((await getNetshortDetail('https://internal/episode/x-123',()=>{called=true})).error,'invalid_path');assert.equal(called,false);
 let r=await getNetshortDetail('/episode/story-123',async()=>new Response(null,{status:302,headers:{location:'https://example.com/'}}));assert.equal(r.error,'provider_redirect_external');
});
test('fetches and matches provider ID',async()=>{
 const r=await getNetshortDetail('/episode/story-123',async()=>new Response(makeHtml(sample)));assert.equal(r.originalId,'123');assert.equal(r.episodes.length,2);
});
