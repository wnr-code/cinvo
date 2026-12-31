import test from 'node:test';
import assert from 'node:assert/strict';
import {parseFlickreelsDetail,getFlickreelsDetail,getFlickreelsPlayback} from '../flickreels-detail.mjs';
function fixture(n=1,host='zshipricf.farsunpteltd.net'){
 const a=[{playlet_id:1,title:2,list:3,introduce:4},'123','A Series',[5,10,15],'Synopsis',
 {chapter_id:6,chapter_num:7,is_lock:8},'101',1,0,null,
 {chapter_id:11,chapter_num:12,is_lock:8},'102',2,null,null,
 {chapter_id:16,chapter_num:17,is_lock:18},'103',3,1,null,
 {chapter_id:n===1?6:11,chapter_num:n===1?7:12,hls_url:21},`https://${host}/test.m3u8`];
 return `<script id="__NUXT_DATA__" type="application/json">${JSON.stringify(a)}</script>`;
}
test('parses real source identities and lock flags with only valid public media',()=>{
 const d=parseFlickreelsDetail(fixture(),'123',1);assert.deepEqual(d.episodes,[{originalId:'101',number:1,locked:false},{originalId:'102',number:2,locked:false},{originalId:'103',number:3,locked:true}]);assert.equal(d.playback.originalId,'101');
 assert.equal(parseFlickreelsDetail(fixture(),'999',1),null);assert.equal(parseFlickreelsDetail(fixture(1,'evil.example'),'123',1).playback,undefined);assert.equal(parseFlickreelsDetail(fixture(),'123',3).playback,undefined);
});
test('requests only open selected source episode and checks chapter identity',async()=>{
 const path='/playlist/a-series/123/episode-1',calls=[];
 const f=async url=>{calls.push(url);return new Response(fixture(url.endsWith('episode-2')?2:1))};
 const e=await getFlickreelsPlayback(path,2,f);assert.equal(e.episodeId,'102');assert.equal(e.format,'hls');assert.equal(calls.length,1);assert.match(calls[0],/episode-2$/);
 calls.length=0;assert.equal((await getFlickreelsPlayback(path,3,f)).error,'source_locked');assert.equal(calls.length,1);
 let called=false;assert.equal((await getFlickreelsDetail('https://bad.example/',()=>{called=true})).error,'invalid_path');assert.equal(called,false);
 const redirect=await getFlickreelsDetail(path,async()=>new Response(null,{status:302,headers:{location:'https://bad.example/'}}));assert.equal(redirect.error,'provider_redirect_external');
});
test('supports Indonesian source path without changing its identity',async()=>{
 let fetched='';const r=await getFlickreelsDetail('/id/playlist/cinta-terkhianati/123/episode-1',async u=>{fetched=u;return new Response(fixture())});assert.equal(r.originalId,'123');assert.match(fetched,/\/id\/playlist\/cinta-terkhianati\/123\/episode-1$/);
});

test('fetches selected public episode afresh on every playback request',async()=>{
 let count=0;const path='/playlist/a-series/123/episode-1';
 const f=async url=>{count++;assert.match(url,/episode-2$/);return new Response(fixture(2))};
 assert.equal((await getFlickreelsPlayback(path,2,f)).episodeId,'102');
 assert.equal((await getFlickreelsPlayback(path,2,f)).episodeId,'102');
 assert.equal(count,2);
});
test('extracts a source poster for the same verified series only',()=>{
 const html='<script id="__NUXT_DATA__" type="application/json">'+JSON.stringify([{playlet_id:1,title:2,list:3,cover:9},'123','Judul',[4],{chapter_id:5,chapter_num:6,is_lock:7},'111',1,0,null,'https://zshipubcf.farsunpteltd.com/poster.jpg'])+'</script>';
 const result=parseFlickreelsDetail(html,'123');assert.equal(result.coverUrl,'https://zshipubcf.farsunpteltd.com/poster.jpg');assert.equal(parseFlickreelsDetail(html,'999'),null);
});
