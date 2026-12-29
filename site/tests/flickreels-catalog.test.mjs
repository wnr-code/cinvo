import {test} from 'node:test';
import assert from 'node:assert/strict';
import {flickreelsSnapshot} from '../flickreels-snapshot.mjs';
import {mergeFlickreelsCatalog} from '../flickreels-catalog.mjs';

test('supplied snapshot keeps provider identity and only episode-one page metadata',()=>{
 assert.equal(flickreelsSnapshot.length,1454);
 assert.equal(new Set(flickreelsSnapshot.map(x=>x.originalId)).size,1454);
 for(const x of flickreelsSnapshot){
  const u=new URL(x.sourceUrl);
  assert.equal(x.provider,'flickreels');assert.equal(u.origin,'https://www.flickreels.net');
  assert.match(u.pathname,new RegExp('^/id/playlist/[a-z0-9-]+/'+x.originalId+'/episode-1/?$'));
  assert.equal('url' in x,false);assert.equal('locked' in x,false);
 }
});
test('live metadata overrides snapshot for the same provider id, without mixing providers',()=>{
 const snapshot=[{provider:'flickreels',originalId:'1',title:'Old title',sourceUrl:'https://www.flickreels.net/id/playlist/old/1/episode-1'}];
 const live={provider:'flickreels',items:[{provider:'flickreels',originalId:'1',title:'New title',sourceUrl:'https://www.flickreels.net/id/playlist/new/1/episode-1',coverUrl:'https://zshipubcf.farsunpteltd.com/x.jpg'},{provider:'netshort',originalId:'2',title:'Wrong provider'}]};
 const merged=mergeFlickreelsCatalog(live,snapshot);assert.equal(merged.catalogSource,'live_and_snapshot');assert.equal(merged.items.length,1);assert.equal(merged.items[0].title,'New title');assert.match(merged.items[0].sourceUrl,/playlist\/new/);
});
test('snapshot remains available and clearly marked when source is temporarily unavailable',()=>{
 const merged=mergeFlickreelsCatalog({error:'provider_unavailable'});assert.equal(merged.catalogSource,'snapshot');assert.equal(merged.items.length,1454);assert.match(merged.notice,/metadata/);
});
test('English supplied catalog uses independent source IDs and no duplicated IDs',async()=>{
 const {flickreelsSnapshotFor}=await import('../flickreels-catalog.mjs');const rows=flickreelsSnapshotFor('en');
 assert.equal(rows.length,1382);assert.equal(new Set(rows.map(x=>x.originalId)).size,rows.length);
 for(const x of rows)assert.match(new URL(x.sourceUrl).pathname,new RegExp('^/playlist/[a-z0-9-]+/'+x.originalId+'/episode-1/?$'));
});
test('invalid upstream route cannot overwrite a valid snapshot identity',()=>{
 const snapshot=[{provider:'flickreels',originalId:'1',title:'Kept',sourceUrl:'https://www.flickreels.net/id/playlist/kept/1/episode-1'}];
 const live={provider:'flickreels',items:[{provider:'flickreels',originalId:'1',title:'Bad',sourceUrl:'https://www.flickreels.net/movie/other-1'}]};
 assert.equal(mergeFlickreelsCatalog(live,snapshot).items[0].title,'Kept');
});
