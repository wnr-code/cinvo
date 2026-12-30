import test from 'node:test';
import assert from 'node:assert/strict';
import {parseOpenMedia,handleShortmaxProxy} from '../shortmax-proxy.mjs';
const html=a=>`<script id="__NUXT_DATA__" type="application/json">${JSON.stringify(a)}</script>`;
test('only reads plain public media for the requested source identity and allowed host',()=>{
 const a=[{shortPlayId:1,episodeList:2},123,[3],{episodeNum:4,encryptedVideoUrl:5},1,JSON.stringify({video_720:'https://akamai-static.shorttv.live/hls/a.m3u8'})];
 assert.match(parseOpenMedia(html(a),'123',1),/^https:\/\/akamai-static\.shorttv\.live\//);assert.equal(parseOpenMedia(html(a),'999',1),null);assert.equal(parseOpenMedia(html(a),'123',2),null);
 a[5]=JSON.stringify({video_720:'https://evil.example/a.m3u8'});assert.equal(parseOpenMedia(html(a),'123',1),null);a[5]='not plaintext';assert.equal(parseOpenMedia(html(a),'123',1),null);
});
test('refuses arbitrary paths and invalid inputs without upstream requests',async()=>{
 let calls=0;const f=async()=>{calls++;throw Error('unexpected')};let r=await handleShortmaxProxy(new Request('https://cinvo.test/api/v1/providers/shortmax/proxy-v1.m3u8?path=https://evil.example&episode=1'),f,class{});assert.equal(r.status,400);assert.equal(calls,0);
 r=await handleShortmaxProxy(new Request('https://cinvo.test/api/v1/providers/shortmax/proxy-v1.m3u8?path=%2Fid%2Fdrama%2Ftest-123&episode=0'),f,class{});assert.equal(r.status,400);assert.equal(calls,0);
});
test('never requests media for an episode marked locked by source',async()=>{
 const seen=[];const f=async u=>{seen.push(u);return new Response('<html></html>')};class FakeRewriter{constructor(){this.h={}}on(s,h){this.h[s]=h;return this}transform(){const elem=o=>({getAttribute:k=>o[k]??null});if(this.h['a.episode[href]']){this.h['meta[property]'].element(elem({property:'og:title',content:'Test'}));this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/drama/test-123'}));this.h['a.episode[href]'].element(elem({href:'/id/episode/test-123-2'}))}else{this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/episode/test-123-1'}));this.h['a.all-episodes-list-item[href]'].element(elem({href:'/id/episode/test-123-2',class:'all-episodes-list-item locked'}))}return new Response('ok')}}
 const r=await handleShortmaxProxy(new Request('https://cinvo.test/api/v1/providers/shortmax/proxy-v1.m3u8?path=%2Fid%2Fdrama%2Ftest-123&episode=2'),f,FakeRewriter);assert.equal(r.status,403);assert.equal(seen.length,2);assert.ok(seen.every(u=>u.startsWith('https://www.shorttv.live/')));
});
test('rechecks access before using a cached playlist',async()=>{
 let locked=false, playlistLoads=0;
 const media=html([{shortPlayId:1,episodeList:2},123,[3],{episodeNum:4,encryptedVideoUrl:5},1,JSON.stringify({video_720:'https://akamai-static.shorttv.live/hls/a.m3u8'})]);
 const f=async u=>{if(u.startsWith('https://akamai-static.shorttv.live/')){playlistLoads++;return new Response('#EXTM3U\n#EXTINF:1,\nseg.ts\n')}if(u.endsWith('/id/episode/test-123-1'))return new Response(media);return new Response('<html></html>')};
 class FakeRewriter{constructor(){this.h={}}on(s,h){this.h[s]=h;return this}transform(){const elem=o=>({getAttribute:k=>o[k]??null});if(this.h['a.episode[href]']){this.h['meta[property]'].element(elem({property:'og:title',content:'Test'}));this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/drama/test-123'}));this.h['a.episode[href]'].element(elem({href:'/id/episode/test-123-1'}))}else{this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/episode/test-123-1'}));this.h['a.all-episodes-list-item[href]'].element(elem({href:'/id/episode/test-123-1',class:'all-episodes-list-item'+(locked?' locked':'')}))}return new Response('ok')}}
 const url='https://cinvo.test/api/v1/providers/shortmax/proxy-v1.m3u8?path=%2Fid%2Fdrama%2Ftest-123&episode=1';
 assert.equal((await handleShortmaxProxy(new Request(url),f,FakeRewriter)).status,200);assert.equal(playlistLoads,1);
 locked=true;assert.equal((await handleShortmaxProxy(new Request(url),f,FakeRewriter)).status,403);assert.equal(playlistLoads,1);
});


test('selects the highest-bandwidth variant before exposing media segments',async()=>{
 const media=html([{shortPlayId:1,episodeList:2},123,[3],{episodeNum:4,encryptedVideoUrl:5},1,JSON.stringify({video_720:'https://akamai-static.shorttv.live/master.m3u8'})]);
 const seen=[];
 const f=async u=>{
  seen.push(String(u));
  if(String(u)==='https://www.shorttv.live/id/episode/test-123-1')return new Response(media);
  if(String(u).startsWith('https://www.shorttv.live/'))return new Response('<html></html>');
  if(String(u)==='https://akamai-static.shorttv.live/master.m3u8')return new Response('#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nlow/index.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=1800000\nhigh/index.m3u8\n');
  if(String(u)==='https://akamai-static.shorttv.live/high/index.m3u8')return new Response('#EXTM3U\n#EXTINF:4,\nseg-1.ts\n#EXTINF:4,\nseg-2.ts\n');
  if(String(u)==='https://akamai-static.shorttv.live/seg-1.ts'||String(u)==='https://akamai-static.shorttv.live/seg-2.ts')return new Response(new Uint8Array([0x47,0x40,0,0]));
  return new Response('missing',{status:404});
 };
 class FakeRewriter{
  constructor(){this.h={}}
  on(selector,handler){this.h[selector]=handler;return this}
  transform(){
   const elem=o=>({getAttribute:k=>o[k]??null});
   if(this.h['a.episode[href]']){
    this.h['meta[property]'].element(elem({property:'og:title',content:'Test'}));
    this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/drama/test-123'}));
    this.h['a.episode[href]'].element(elem({href:'/id/episode/test-123-1'}));
   }else{
    this.h['meta[property]'].element(elem({property:'og:url',content:'https://www.shorttv.live/id/episode/test-123-1'}));
    this.h['a.all-episodes-list-item[href]'].element(elem({href:'/id/episode/test-123-1',class:'all-episodes-list-item'}));
   }
   return new Response('ok');
  }
 }
 const url='https://cinvo.test/api/v1/providers/shortmax/proxy-v1.m3u8?path=%2Fid%2Fdrama%2Ftest-123&episode=1';
 const response=await handleShortmaxProxy(new Request(url),f,FakeRewriter);
 assert.equal(response.status,200,seen.join('\n'));
 const body=await response.text();
 assert.match(body,/segment\?path=/);
 assert.ok(seen.includes('https://akamai-static.shorttv.live/high/index.m3u8'));
 assert.ok(!seen.includes('https://akamai-static.shorttv.live/low/index.m3u8'));
});
