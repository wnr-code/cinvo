import test from 'node:test';
import assert from 'node:assert/strict';
import {createShortmaxDetailHandler,getShortmaxDetail} from '../shortmax-detail.mjs';
const elem=obj=>({getAttribute:key=>obj[key]??null});
test('metadata preserves series identity, episode order, and unknown availability',()=>{
 const h=createShortmaxDetailHandler('123','/drama/story-123');
 h.meta(elem({property:'og:title',content:'A &amp; B'}));h.meta(elem({property:'og:description',content:'Synopsis'}));h.meta(elem({property:'og:url',content:'https://www.shorttv.live/drama/story-123'}));
 h.episode(elem({href:'/episode/story-123-2'}));h.episode(elem({href:'/episode/story-123-1'}));h.episode(elem({href:'/episode/other-999-1'}));h.episode(elem({href:'/episode/story-123-2'}));
 const r=h.finish();assert.equal(r.title,'A & B');assert.deepEqual(r.episodes,[{originalId:null,number:1,locked:null},{originalId:null,number:2,locked:null}]);
});
test('rejects mismatched canonical and arbitrary paths',async()=>{
 const h=createShortmaxDetailHandler('123','/drama/story-123');h.meta(elem({property:'og:title',content:'Story'}));h.meta(elem({property:'og:url',content:'https://www.shorttv.live/drama/wrong-999'}));h.episode(elem({href:'/episode/story-123-1'}));assert.equal(h.finish().error,'provider_empty_or_changed');
 let called=false;const r=await getShortmaxDetail('https://example.com/drama/story-123',()=>{called=true});assert.equal(r.error,'invalid_path');assert.equal(called,false);
});
test('rejects external redirects',async()=>{const r=await getShortmaxDetail('/drama/story-123',async()=>new Response(null,{status:302,headers:{location:'https://example.com'}}));assert.equal(r.error,'provider_redirect_external')});
test('accepts encoded Unicode in public slugs but rejects encoded path separators',async()=>{
 const h=createShortmaxDetailHandler('64390','/drama/bestie%E2%80%99s-skin-hunger-trap-64390');h.meta(elem({property:'og:title',content:'Story'}));h.meta(elem({property:'og:url',content:'https://www.shorttv.live/drama/bestie%E2%80%99s-skin-hunger-trap-64390'}));h.episode(elem({href:'/episode/bestie%E2%80%99s-skin-hunger-trap-64390-1'}));assert.equal(h.finish().episodes.length,1);
 let called=false;const r=await getShortmaxDetail('/drama/%2Fhidden-123',()=>{called=true});assert.equal(r.error,'invalid_path');assert.equal(called,false);
});
test('accepts Indonesian ShortMax source paths and keeps episode identity',()=>{
 const h=createShortmaxDetailHandler('46647','/id/drama/bos-mafia-adalah-ayah-anakku-46647');
 h.meta(elem({property:'og:title',content:'Bos Mafia Adalah Ayah Anakku'}));h.meta(elem({property:'og:url',content:'https://www.shorttv.live/id/drama/bos-mafia-adalah-ayah-anakku-46647'}));h.episode(elem({href:'/id/episode/bos-mafia-adalah-ayah-anakku-46647-8'}));
 const r=h.finish();assert.equal(r.originalId,'46647');assert.equal(r.episodes[0].number,8);assert.equal(r.episodes[0].locked,null);
});
test('uses only matching source series to extend episode metadata from public page',()=>{
 const h=createShortmaxDetailHandler('123','/id/drama/cerita-123');h.meta(elem({property:'og:title',content:'Cerita'}));h.meta(elem({property:'og:url',content:'https://www.shorttv.live/id/drama/cerita-123'}));h.episode(elem({href:'/id/episode/cerita-123-1'}));
 const table=[{shortPlayId:1,episodeList:2},123,[3,5],{episodeNum:4},1,{episodeNum:6},2,{shortPlayId:8,episodeList:9},999,[10],{episodeNum:11},99];h.nuxt({text:JSON.stringify(table)});
 assert.deepEqual(h.finish().episodes,[{originalId:null,number:1,locked:null},{originalId:null,number:2,locked:null}]);
});
test('reads source episode lock markers only for the same canonical series',async()=>{
 const {createShortmaxEpisodeStatusHandler}=await import('../shortmax-detail.mjs');
 const h=createShortmaxEpisodeStatusHandler('123','/id/episode/cerita-123-1');h.meta(elem({property:'og:url',content:'https://www.shorttv.live/id/episode/cerita-123-1'}));
 h.episode(elem({href:'/id/episode/cerita-123-1',class:'all-episodes-list-item active'}));h.episode(elem({href:'/id/episode/cerita-123-2',class:'all-episodes-list-item locked'}));h.episode(elem({href:'/id/episode/other-123-3',class:'all-episodes-list-item locked'}));h.episode(elem({href:'/id/episode/cerita-123-4',class:'all-episodes-list-item unknown-new-state'}));
 assert.deepEqual([...h.finish()],[[1,false],[2,true]]);
 const wrong=createShortmaxEpisodeStatusHandler('123','/id/episode/cerita-123-1');wrong.meta(elem({property:'og:url',content:'https://www.shorttv.live/id/episode/wrong-999-1'}));wrong.episode(elem({href:'/id/episode/cerita-123-2',class:'all-episodes-list-item locked'}));assert.equal(wrong.finish().size,0);
});
test('conflicting source episode statuses remain unknown',async()=>{
 const {createShortmaxEpisodeStatusHandler}=await import('../shortmax-detail.mjs');const h=createShortmaxEpisodeStatusHandler('123','/episode/cerita-123-1');h.meta(elem({property:'og:url',content:'https://www.shorttv.live/episode/cerita-123-1'}));h.episode(elem({href:'/episode/cerita-123-2',class:'all-episodes-list-item'}));h.episode(elem({href:'/episode/cerita-123-2',class:'all-episodes-list-item locked'}));assert.equal(h.finish().get(2),null);
});
