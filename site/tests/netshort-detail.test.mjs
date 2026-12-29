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
const htmlWithInitial = (detail, initial) => '<script>self.__next_f.push('+JSON.stringify([1,'6:["$",{"shortPlayDetailVo":'+JSON.stringify(detail)+',"initialCurrentEpisodeInfo":'+JSON.stringify(initial)+'}]'])+')</script>';
test('returns only the source-provided initial video explicitly marked unlocked in both records',()=>{
 const initial={episodeId:'101',episodeNo:1,isLock:false,playVoucher:'https://cfcdn.netshort.com/video?auth_key=test'};
 const parse=initial=>parseNetshortDetail(htmlWithInitial(sample,initial),'123');
 assert.equal(parse(initial).playback.originalId,'101');
 assert.equal(parse({...initial,isLock:true}).playback,undefined);
 assert.equal(parse({...initial,episodeId:'102',episodeNo:2}).playback,undefined);
 assert.equal(parse({...initial,episodeId:'999'}).playback,undefined);
 assert.equal(parse({...initial,playVoucher:'https://example.com/video'}).playback,undefined);
 assert.equal(parse({...initial,playVoucher:'https://cfcdn.netshort.com.example.org/video'}).playback,undefined);
});
test('fetches only explicitly open requested episodes and verifies identity',async()=>{
 const {getNetshortPlayback}=await import('../netshort-detail.mjs');
 const initial={episodeId:'101',episodeNo:1,isLock:false,playVoucher:'https://cfcdn.netshort.com/first'};
 const ep2={episodeId:'102',episodeNo:2,isLock:false,playVoucher:'https://cfcdn.netshort.com/second'};
 const open={...sample,videoEpisodeInfos:[{episodeId:'101',episodeNo:1,isLock:false},{episodeId:'102',episodeNo:2,isLock:false},{episodeId:'103',episodeNo:3,isLock:true}]};
 const calls=[];const fetcher=async url=>{calls.push(url);return new Response(htmlWithInitial(open,url.endsWith('-ep-2')?ep2:initial))};
 const r=await getNetshortPlayback('/episode/story-123',2,fetcher);assert.equal(r.episodeId,'102');assert.equal(r.number,2);assert.equal(calls.length,2);assert.match(calls[1],/-ep-2$/);
 calls.length=0;assert.equal((await getNetshortPlayback('/episode/story-123',3,fetcher)).error,'source_locked');assert.equal(calls.length,1);
 calls.length=0;assert.equal((await getNetshortPlayback('/episode/story-123',4,fetcher)).error,'episode_not_found');assert.equal(calls.length,1);
 calls.length=0;assert.equal((await getNetshortPlayback('/episode/story-123',1.5,fetcher)).error,'invalid_episode');assert.equal(calls.length,0);
 const mismatch=async url=>new Response(htmlWithInitial(open,initial));assert.equal((await getNetshortPlayback('/episode/story-123',2,mismatch)).error,'video_unavailable');
});
test('exposes only source-provided WebVTT subtitles for the same open episode',async()=>{
 const initial={episodeId:'101',episodeNo:1,isLock:false,playVoucher:'https://cfcdn.netshort.com/video',subtitleList:[
  {format:'webvtt',subtitleLanguage:'id_ID',url:'https://cfcdn.netshort.com/id'},
  {format:'webvtt',subtitleLanguage:'fr_FR',url:'https://cfcdn.netshort.com/fr'},
  {format:'webvtt',subtitleLanguage:'id_ID',url:'https://cfcdn.netshort.com/duplicate'},
  {format:'webvtt',subtitleLanguage:'en_US',url:'https://bad.example/en'},
  {format:'srt',subtitleLanguage:'es_ES',url:'https://cfcdn.netshort.com/es'}]};
 const r=parseNetshortDetail(htmlWithInitial(sample,initial),'123');assert.deepEqual(r.playback.subtitles.map(x=>x.language),['id-ID','fr-FR']);
 assert.equal(parseNetshortDetail(htmlWithInitial(sample,{...initial,isLock:true}),'123').playback,undefined);
 const localized=await getNetshortDetail('/id/episode/kisah-123',async()=>new Response(htmlWithInitial(sample,initial)));assert.equal(localized.originalId,'123');
});
test('exposes Indonesian variant only from source-provided safe mapping',()=>{
 const localized={...sample,languageDetail:{id_ID:{value1:'/id/episode/kisah-456'}}};
 assert.equal(parseNetshortDetail(makeHtml(localized),'123').indonesianPath,'/id/episode/kisah-456');
 const malicious={...sample,languageDetail:{id_ID:{value1:'https://bad.example/id/episode/kisah-456'}}};
 assert.equal(parseNetshortDetail(makeHtml(malicious),'123').indonesianPath,undefined);
});
