import {test} from 'node:test';
import assert from 'node:assert/strict';
import {
  WETV_PROVIDER,
  normalizeWeTVUrl,
  normalizeWeTVTitle,
  normalizeWeTVEpisodes,
  getWeTVPlaybackTarget
} from '../wetv-provider.mjs';

test('WeTV provider points only to the official website',()=>{
  assert.equal(WETV_PROVIDER.id,'wetv');
  assert.equal(normalizeWeTVUrl('/id'),'https://wetv.vip/id');
  assert.throws(()=>normalizeWeTVUrl('https://example.com/id'));
  assert.throws(()=>normalizeWeTVUrl('http://wetv.vip/id'));
  assert.throws(()=>normalizeWeTVUrl('https://wetv.vip.evil.test/id'));
});

test('normalizes a WeTV title without inventing a media stream',()=>{
  const title=normalizeWeTVTitle({
    originalId:'nmrrmu3fs9sldn4',
    title:'Liao Zhai',
    officialUrl:'https://wetv.vip/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai'
  });
  assert.equal(title.provider,'wetv');
  assert.equal(title.key,'wetv:nmrrmu3fs9sldn4');
  assert.equal(title.officialUrl,'https://wetv.vip/id/fullplay/nmrrmu3fs9sldn4-Liao_Zhai');
  assert.throws(()=>normalizeWeTVTitle({originalId:'1',title:'Bad',officialUrl:'https://evil.test/watch'}));
});

test('normalizes episode metadata, removes duplicate IDs and sorts by number',()=>{
  const episodes=normalizeWeTVEpisodes([
    {originalId:'e2',number:2,locked:true},
    {originalId:'e1',number:1,locked:false},
    {originalId:'e2',number:3},
    {originalId:'bad',number:0}
  ]);
  assert.deepEqual(episodes,[
    {originalId:'e1',number:1,title:'Episode 1',locked:false},
    {originalId:'e2',number:2,title:'Episode 2',locked:true}
  ]);
});

test('playback target opens the official page and never exposes a stream URI',()=>{
  const target=getWeTVPlaybackTarget({
    originalId:'series-1',
    title:'Series',
    officialUrl:'https://wetv.vip/id/fullplay/series-1-Series'
  },{originalId:'episode-1'});
  assert.equal(target.mode,'official_external');
  assert.equal(target.mediaUri,null);
  assert.equal(target.requiresOfficialPlaybackIntegration,true);
  assert.equal(target.url,'https://wetv.vip/id/fullplay/series-1-Series');
});
