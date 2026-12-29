import {test} from 'node:test';import assert from 'node:assert/strict';import {createPublicCatalogHandler,getPublicCatalog} from '../public-catalog.mjs';
function anchor(h,href,text){let end;h.element({getAttribute:()=>href,onEndTag:f=>{end=f}});h.text({text});if(end)end()}
test('sources keep their own identity even for matching numeric ids',()=>{const a=createPublicCatalogHandler('shortmax'),b=createPublicCatalogHandler('flickreels');anchor(a,'/drama/alpha-42','Shared');anchor(b,'/movie/alpha-42','Shared');assert.equal(a.items.get('42').provider,'shortmax');assert.equal(b.items.get('42').provider,'flickreels')});
test('unsafe and invalid links are excluded',()=>{const h=createPublicCatalogHandler('shortmax');anchor(h,'https://evil.test/drama/a-42','Fake');anchor(h,'/drama/a-42?x=1','Fake');assert.equal(h.items.size,0)});
test('unconfigured providers are never contacted',async()=>{let called=false;const r=await getPublicCatalog('other',async()=>{called=true});assert.equal(r.error,'unsupported_provider');assert.equal(called,false)});
test('external redirects are refused',async()=>{const r=await getPublicCatalog('shortmax',async()=>new Response(null,{status:302,headers:{location:'https://evil.test/'}}),class {});assert.equal(r.error,'provider_redirect_external')});
test('flickreels playlist paths use the provider series ID',()=>{let h=createPublicCatalogHandler('flickreels');anchor(h,'/playlist/story/987/episode-1','Title');assert.equal(h.items.get('987').title,'Title')});
test('shortmax episode thumbnail enriches same series without inventing a title',()=>{let h=createPublicCatalogHandler('shortmax');anchor(h,'/drama/story-8','Original');let end;h.element({getAttribute:()=>'/episode/story-8-1',onEndTag:f=>end=f});h.image({getAttribute:n=>n==='src'?'https://akamai-static.shorttv.live/images/cover.jpg':'Original'});end();assert.equal(h.items.get('8').title,'Original');assert.equal(h.items.get('8').coverUrl,'https://akamai-static.shorttv.live/images/cover.jpg')});
test('uses Indonesian ShortMax paths while preserving provider series identity',()=>{
 const h=createPublicCatalogHandler('shortmax');anchor(h,'/id/drama/dubbingrahasia-di-balik-jantung-62116','[Dubbing]Rahasia di Balik Jantung');
 const item=h.items.get('62116');assert.equal(item.provider,'shortmax');assert.equal(item.title,'[Dubbing]Rahasia di Balik Jantung');assert.equal(item.sourceUrl,'https://www.shorttv.live/id/drama/dubbingrahasia-di-balik-jantung-62116');
});
test('localized episode thumbnail maps to the same localized drama',()=>{
 const h=createPublicCatalogHandler('shortmax');let end;h.element({getAttribute:()=>'/id/episode/cerita-62116-1',onEndTag:f=>end=f});h.image({getAttribute:n=>n==='src'?'https://akamai-static.shorttv.live/images/a.jpg':'Cerita'});end();assert.equal(h.items.get('62116').sourceUrl,'https://www.shorttv.live/id/drama/cerita-62116');
});
test('ShortMax catalog requests Indonesian homepage',async()=>{
 let target='';await getPublicCatalog('shortmax',async url=>{target=url;return new Response(null,{status:503})});assert.equal(target,'https://www.shorttv.live/id/');
});

test('Indonesian FlickReels catalog keeps localized episode-one link and series ID',()=>{
 const h=createPublicCatalogHandler('flickreels');anchor(h,'/id/playlist/cinta-terkhianati/2560/episode-1','Cinta Terkhianati');
 assert.equal(h.items.get('2560').sourceUrl,'https://www.flickreels.net/id/playlist/cinta-terkhianati/2560/episode-1');
});
test('FlickReels catalog requests the Indonesian homepage',async()=>{let target='';await getPublicCatalog('flickreels',async u=>{target=u;return new Response(null,{status:503})});assert.equal(target,'https://www.flickreels.net/id/')});
test('English provider catalogs use the source English homepage',async()=>{
 for(const provider of ['shortmax','flickreels']){let target='';await getPublicCatalog(provider,async u=>{target=u;return new Response(null,{status:503})},class {},'en');assert.equal(target,provider==='shortmax'?'https://www.shorttv.live/':'https://www.flickreels.net/');}
});
