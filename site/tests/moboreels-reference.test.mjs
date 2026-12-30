import test from 'node:test';
import assert from 'node:assert/strict';
import { parseMoboreelsDrama, parseMoboreelsEpisode, episodeAccess } from '../moboreels-reference.mjs';

const ep1 = '238528961018880867', ep2 = '238528961018880869', ep9 = '238528961018880881';
const signedUrl = 'https:\\u002F\\u002Foverseas-video.cdreader.com\\u002F008774d6vodsgp1490802114\\u002Ff0.mp4?t=6b34b784&us=15a2cb7fd1444494851b84989791c8db&whref=*.bestreels.net&sign=abc';
// Drama pages list episodes in the payload body; values may be parameter refs.
function dramaPage({ free = ep1, paid = ep9, withList = true } = {}) {
  const list = withList
    ? `list:[{episId:f,episNum:1,isFree:d,isLock:c,mediaUrl:"https:\\u002F\\u002Fdead.example\\u002Flist.mp4"},{episId:"${ep2}",episNum:2,isFree:d,isLock:c},{episId:g,episNum:9,isFree:c,isLock:d}],`
    : '';
  const body = `bt.title=e;series:{seriesId:a,seriesName:e};${list}detail:{episId:238528961018880860,episIdStr:f,mediaUrl:h};`;
  const args = `293860322,"Alpha's Hidden Heir",!1,!0,"${free}","${paid}","${signedUrl.replace(/"/g, '\\"')}"`;
  return `<html><head><meta  property="og:title" content="Alpha&#x27;s Hidden Heir Full Movie - 60 Episodes - MoboReels"/><meta  property="og:description" content="A werewolf romance &amp; family saga"/><meta  property="og:image" content="https://video-cdn3.cdreader.com//backend/2242721798455246007.webp"/></head><body><script>window.__NUXT__=(function(a,e,c,d,f,g,h){${body}}(${args}));</script></body></html>`;
}
// Episode pages carry the flat detail object with their own media.
function episodePage({ idStr = ep1, num = 1, isFree = '!0', isLock = '!1', media = signedUrl, m3u8 = null, duration = '112' } = {}) {
  const mediaField = media === null ? '' : `,mediaUrl:"${media}"`;
  const m3u8Field = m3u8 === null ? '' : `,m3u8Url:"${m3u8}"`;
  return `<html><script>window.__NUXT__=(function(a,b,c,d){detail:{episId:238528961018880860,episIdStr:"${idStr}",episNum:${num},isFree:${isFree},isLock:${isLock},duration:${duration}${mediaField}${m3u8Field}};}("x","y",!0,!1));</script></html>`;
}
test('drama page maps the payload episode list with source-derived access', () => {
  const result = parseMoboreelsDrama(dramaPage());
  assert.equal(result.error, undefined);
  assert.equal(result.title, "Alpha's Hidden Heir");
  assert.equal(result.synopsis, 'A werewolf romance & family saga');
  assert.equal(result.coverUrl, 'https://video-cdn3.cdreader.com//backend/2242721798455246007.webp');
  assert.deepEqual(result.episodes, [
    {originalId:ep1, number:1, locked:false},
    {originalId:ep2, number:2, locked:false},
    {originalId:ep9, number:9, locked:true},
  ]);
});
test('episodes without explicit flags stay unknown and pages without a list fail closed', () => {
  // Both flags unresolved: access unknown, never guessed from media presence.
  const page = dramaPage().replace('list:[{episId:f,episNum:1,isFree:d,isLock:c', 'list:[{episId:f,episNum:1');
  const result = parseMoboreelsDrama(page);
  assert.equal(result.episodes[0].locked, null);
  const noList = parseMoboreelsDrama(dramaPage({withList:false}));
  assert.equal(noList.error, 'provider_empty_or_changed');
  assert.equal(parseMoboreelsDrama('<html>challenge</html>').error, 'provider_empty_or_changed');
});
test('episode page binds its media to its own identity and the source cdn', () => {
  const media = parseMoboreelsEpisode(episodePage(), {episodeId:ep1, number:1});
  assert.equal(media.error, undefined);
  assert.equal(media.access, 'free');
  assert.equal(media.format, 'mp4');
  assert.equal(media.duration, 112);
  assert.equal(media.url, 'https://overseas-video.cdreader.com/008774d6vodsgp1490802114/f0.mp4?t=6b34b784&us=15a2cb7fd1444494851b84989791c8db&whref=*.bestreels.net&sign=abc');
  assert.equal(parseMoboreelsEpisode(episodePage(), {episodeId:ep2, number:1}).error, 'provider_identity_mismatch');
  assert.equal(parseMoboreelsEpisode(episodePage(), {episodeId:ep1, number:2}).error, 'provider_identity_mismatch');
});
test('locked episodes expose no media and foreign hosts or non-mp4 forms are refused', () => {
  const locked = parseMoboreelsEpisode(episodePage({idStr:ep9, num:9, isFree:'!1', isLock:'!0', media:null}), {episodeId:ep9, number:9});
  assert.equal(locked.access, 'paid');
  assert.equal('url' in locked, false);
  const foreign = parseMoboreelsEpisode(episodePage({media:'https:\\u002F\\u002Fevil.example\\u002Ff0.mp4'}), {episodeId:ep1, number:1});
  assert.equal('url' in foreign, false);
  const hls = parseMoboreelsEpisode(episodePage({media:null, m3u8:'https:\\u002F\\u002Foverseas-v.cdreader.com\\u002Fadp.m3u8'}), {episodeId:ep1, number:1});
  assert.equal('url' in hls, false);
  assert.equal(parseMoboreelsEpisode('', {episodeId:ep1, number:1}).error, 'provider_empty_or_changed');
  assert.equal(parseMoboreelsEpisode('<html></html>', {episodeId:'x', number:1}).error, 'invalid_episode');
  assert.equal(parseMoboreelsEpisode('<html></html>', {episodeId:ep1}).error, 'invalid_episode');
});
test('access is decided only by explicit source flags', () => {
  assert.equal(episodeAccess(true, false), 'free');
  assert.equal(episodeAccess(false, true), 'paid');
  assert.equal(episodeAccess(true, true), 'paid');
  assert.equal(episodeAccess(undefined, undefined), 'unknown');
  assert.equal(episodeAccess(null, false), 'unknown');
});

test('only explicit same-origin provider language links are accepted', () => {
  const html = dramaPage().replace('</head>', `<link rel="alternate" hreflang="id" href="https://www.moboreels.com/drama/suami-286495414"><link href="https://www.moboreels.com/drama/husband-257885322" rel="alternate" hreflang="en"><link rel="alternate" hreflang="id" href="https://evil.example/drama/hijack-123456789"></head>`);
  const paths = parseMoboreelsDrama(html).languagePaths;
  assert.deepEqual(paths, {id:'/drama/suami-286495414',en:'/drama/husband-257885322'});
  const malicious = dramaPage().replace('</head>', `<link rel="alternate" hreflang="id" href="https://evil.example/drama/hijack-123456789"></head>`);
  assert.equal(parseMoboreelsDrama(malicious).languagePaths, undefined);
});
