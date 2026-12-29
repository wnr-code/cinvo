import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createAnchorHandler,getNetshortCatalog} from '../netshort-catalog.mjs';
function anchor(h,href,text) { let end; h.element({getAttribute:()=>href,onEndTag:f=>{end=f}});h.text({text});if(end)end(); }
test('extracts provider-scoped ids, rejects offsite and deduplicates IDs',()=>{
 const h=createAnchorHandler();anchor(h,'/episode/a-story-123','Real story');anchor(h,'/episode/duplicate-123','Duplicate');anchor(h,'https://evil.test/episode/a-44','Bad');
 assert.deepEqual([...h.items.values()],[{provider:'netshort',originalId:'123',title:'Real story',sourceUrl:'https://netshort.com/episode/a-story-123'}]);
});
test('upstream errors fail closed without fabricated catalog',async()=>{
 assert.deepEqual(await getNetshortCatalog(async()=>new Response('',{status:403}),class {}),{error:'provider_unavailable',upstreamStatus:403});
});
test('oversized upstream is rejected',async()=>{
 const res=await getNetshortCatalog(async()=>new Response('x',{headers:{'content-length':'2000001'}}),class {});
 assert.equal(res.error,'provider_response_too_large');
});
test('redirects outside the provider origin are refused',async()=>{
 const result=await getNetshortCatalog(async()=>new Response(null,{status:302,headers:{location:'https://example.org/'}}),class {});
 assert.equal(result.error,'provider_redirect_external');
});
test('redirect loops have a strict limit',async()=>{
 const result=await getNetshortCatalog(async()=>new Response(null,{status:302,headers:{location:'/'}}),class {});
 assert.equal(result.error,'provider_redirect_limit');
});
test('decodes common HTML entities in upstream titles',()=>{
 const h=createAnchorHandler();anchor(h,'/episode/story-4','I&#x27;m &amp; You');
 assert.equal(h.items.get('4').title,"I'm & You");
});
test('cover attaches only from the permitted image host',()=>{
 const h=createAnchorHandler();let end;
 h.element({getAttribute:()=>'/episode/story-6',onEndTag:f=>{end=f}});
 h.image({getAttribute:n=>n==='src'?'https://awscover.netshort.com/covers/6.jpg':'A title'});end();
 assert.equal(h.items.get('6').coverUrl,'https://awscover.netshort.com/covers/6.jpg');
 let end2;h.element({getAttribute:()=>'/episode/story-7',onEndTag:f=>{end2=f}});
 h.image({getAttribute:n=>n==='src'?'https://bad.test/tracker':'Other title'});end2();
 assert.equal(h.items.get('7').coverUrl,undefined);
});
test('localized catalog uses source Indonesian paths without mixing identities',()=>{
 const h=createAnchorHandler('id');anchor(h,'/id/episode/dari-goblin-menjadi-dewa-abadi-123','Dari Goblin Menjadi Dewa Abadi');anchor(h,'/episode/from-goblin-to-god-456','From Goblin to God');
 assert.equal(h.items.size,1);assert.equal(h.items.get('123').sourceUrl,'https://netshort.com/id/episode/dari-goblin-menjadi-dewa-abadi-123');
});
test('catalog selects requested language source without a guessed translation',async()=>{
 let path='';await getNetshortCatalog(async u=>{path=u;return new Response(null,{status:503})},class {},'id');assert.equal(path,'https://netshort.com/id/');
 await getNetshortCatalog(async u=>{path=u;return new Response(null,{status:503})},class {},'en');assert.equal(path,'https://netshort.com/');
});
