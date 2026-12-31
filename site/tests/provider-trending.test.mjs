import {test} from 'node:test';
import assert from 'node:assert/strict';
import {getProviderTrending} from '../provider-trending.mjs';
class Rewriter {
 constructor(){this.handlers={}} on(selector,handler){this.handlers[selector]=handler;return this}
 transform(response){return {arrayBuffer:async()=>{
  const body=await response.json(),handlers=this.handlers;let scopeEnd,headEnd,anchorEnd;
  const scope=handlers[body.scope];scope.element({onEndTag:fn=>scopeEnd=fn});
  handlers.h2.element({onEndTag:fn=>headEnd=fn});handlers.h2.text({text:body.heading});headEnd();
  handlers['a[href]'].element({getAttribute:name=>name==='href'?body.href:null,onEndTag:fn=>anchorEnd=fn});
  if(anchorEnd){handlers['a[href] img'].element({getAttribute:name=>name==='alt'?'Title':name==='src'?'https://awscover.netshort.com/example.jpg':null});anchorEnd()}
  scopeEnd();return new ArrayBuffer(0);
 }}}
}
test('only a verified official popular shelf is returned',async()=>{
 let body={scope:'div.mb-10',heading:'Drama Populer',href:'/id/episode/sample-title-123456789'};
 const fetcher=async()=>Response.json(body);
 const result=await getProviderTrending('netshort','id',fetcher,Rewriter);
 assert.equal(result.items[0].originalId,'123456789');assert.equal(result.catalogSource,'official_trending');
 body={...body,heading:'Drama Terbaru'};assert.equal((await getProviderTrending('netshort','id',fetcher,Rewriter)).error,'provider_ranking_unverified');
 assert.equal((await getProviderTrending('invalid','id',fetcher,Rewriter)).error,'invalid_provider');
});
test('Sereal ranking is read only from the official Most Trending column',async()=>{
 const table=[null,{columnName:2,records:3},'Most Trending',[4],['Reactive',5],{contentId:6,contentName:7,url:8},'268781067845251072','My Amnesiac Husband','https://static.serealshort.com/poster.jpg'];
 class ScriptRewriter {on(selector,handler){this.handler=handler;return this}transform(response){return {arrayBuffer:async()=>{this.handler.text({text:await response.text()});return new ArrayBuffer(0)}}}}
 const result=await getProviderTrending('sereal','id',async()=>new Response(JSON.stringify(table)),ScriptRewriter);
 assert.equal(result.items[0].originalId,'268781067845251072');assert.equal(result.catalogSource,'official_trending');
 table[2]='New Arrivals';assert.equal((await getProviderTrending('sereal','en',async()=>new Response(JSON.stringify(table)),ScriptRewriter)).error,'provider_ranking_unverified');
});
