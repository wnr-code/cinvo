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
