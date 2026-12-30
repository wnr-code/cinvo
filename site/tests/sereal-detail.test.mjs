import test from 'node:test';
import assert from 'node:assert/strict';
import { parseSerealChapters, parseSerealChapterDetail, parseSerealDetail, validContentId, getSerealDetail, getSerealPlayback } from '../sereal-detail.mjs';
import { parseSerealList, getSerealCatalog } from '../sereal-catalog.mjs';
import worker from '../worker.mjs';

const contentId = '256817544709808128';
const seriesPath = '/reel-shorts/my-l-a-fireman-' + contentId + '/1/';
const ch1 = '256817545070518273', ch13 = '256818692082638848';
const playUrl = 'https://new-media-video-sg.serealplus.com/202612301458/f47c529d8a55be994c66a9fba0ad78d5/prod/video/' + contentId + '/EP01/1346bb86e6e94ff5b7a82b4a31064eec-12587352f1f48fe3c603015e0efc93fb-sd-nbv2.mp4';
const chaptersJson = {code:'00000', data:{records:[
  {id:ch1, sequenceNo:1, feeType:0, lockStatus:1, videoDuration:87},
  {id:ch13, sequenceNo:13, feeType:1, lockStatus:2, videoDuration:95},
]}};
const seriesJson = {code:'00000', data:{id:contentId, contentName:'My L.A. Fireman', introduce:'A wildfire romance', contentCoverUrl:'https://static.serealshort.com/new-media/prod/content/cover/x.jpg'}};
function chapterDetailJson({ id = ch1, number = 1, feeType = 0, lockStatus = 1, playUrl: url = playUrl } = {}) {
  return {code:'00000', data:{id, sequenceNo:number, feeType, lockStatus, videoDuration:87, playUrl:url}};
}
test('chapter access follows the source fee flags and never guesses', () => {
  const list = parseSerealChapters(chaptersJson);
  assert.deepEqual(list.episodes, [{originalId:ch1, number:1, locked:false}, {originalId:ch13, number:13, locked:true}]);
  // Either flag marking paid wins; unknown flags stay unknown.
  assert.equal(parseSerealChapters({code:'00000', data:{records:[{id:ch1, sequenceNo:1, feeType:1, lockStatus:1}]}}).episodes[0].locked, true);
  assert.equal(parseSerealChapters({code:'00000', data:{records:[{id:ch1, sequenceNo:1, feeType:0, lockStatus:2}]}}).episodes[0].locked, true);
  assert.equal(parseSerealChapters({code:'00000', data:{records:[{id:ch1, sequenceNo:1}]}}).episodes[0].locked, undefined);
  assert.equal(parseSerealChapters({code:'ERR', data:{records:[]}}).error, 'provider_empty_or_changed');
  // Chapter ids exceed 2^53; only the string form is an identity.
  assert.equal(parseSerealChapters({code:'00000', data:{records:[{id:Number(ch1), sequenceNo:1, feeType:0}]}}).error, 'provider_empty_or_changed');
});
test('chapter detail binds its play url to its own identity and free state', () => {
  const media = parseSerealChapterDetail(chapterDetailJson(), {chapterId:ch1, number:1});
  assert.deepEqual({access:media.access, format:media.format, duration:media.duration, url:media.url}, {access:'free', format:'mp4', duration:87, url:playUrl});
  assert.equal(parseSerealChapterDetail(chapterDetailJson(), {chapterId:ch13, number:1}).error, 'provider_identity_mismatch');
  assert.equal(parseSerealChapterDetail(chapterDetailJson({feeType:1, lockStatus:2}), {chapterId:ch1, number:1}).access, 'paid');
  // A play url on a foreign host or a non-mp4 path is not a stream.
  assert.equal('url' in parseSerealChapterDetail(chapterDetailJson({playUrl:'https://evil.example/a.mp4'}), {chapterId:ch1, number:1}), false);
  assert.equal('url' in parseSerealChapterDetail(chapterDetailJson({playUrl:'https://new-media-video-sg.serealplus.com/path/index.m3u8'}), {chapterId:ch1, number:1}), false);
  assert.equal('url' in parseSerealChapterDetail(chapterDetailJson({playUrl:null}), {chapterId:ch1, number:1}), false);
});
test('series detail carries source metadata and the chapter list', () => {
  const result = parseSerealDetail(seriesJson, chaptersJson);
  assert.equal(result.provider, 'sereal');
  assert.equal(result.originalId, contentId);
  assert.equal(result.title, 'My L.A. Fireman');
  assert.equal(result.synopsis, 'A wildfire romance');
  assert.equal(result.coverUrl, 'https://static.serealshort.com/new-media/prod/content/cover/x.jpg');
  assert.equal(result.episodes.length, 2);
  assert.equal(parseSerealDetail({code:'00000', data:{id:contentId}}, chaptersJson).coverUrl, undefined);
});
test('paths are recognized by their numeric content identity', () => {
  assert.equal(validContentId(seriesPath), contentId);
  assert.equal(validContentId('/reel-shorts/' + contentId), contentId);
  assert.equal(validContentId('/reel-shorts/x-' + contentId + '/7'), contentId);
  assert.equal(validContentId('https://evil.example/reel-shorts/' + contentId), null);
  assert.equal(validContentId('/reel-shorts/short-id-12345'), null);
  assert.equal(validContentId('/category/12-78'), null);
});
function apiFixture({ chapters = chaptersJson, chapterDetail = chapterDetailJson() } = {}) {
  const seen = [];
  const f = async url => {
    seen.push(url);
    if (url.startsWith('https://web-api.serealplus.com/content/video/detail?')) return new Response(JSON.stringify(seriesJson));
    if (url.startsWith('https://web-api.serealplus.com/content/video/chapter/list?')) return new Response(JSON.stringify(chapters));
    if (url.startsWith('https://web-api.serealplus.com/content/video/chapter/detail?')) return new Response(JSON.stringify(chapterDetail));
    throw Error('unexpected ' + url);
  };
  f.seen = seen;
  return f;
}
test('playback serves free chapters only and re-checks the chapter detail', async () => {
  const result = await getSerealPlayback(seriesPath, 1, apiFixture());
  assert.deepEqual({provider:result.provider, originalId:result.originalId, episodeId:result.episodeId, number:result.number, url:result.url, format:result.format, duration:result.duration},
    {provider:'sereal', originalId:contentId, episodeId:ch1, number:1, url:playUrl, format:'mp4', duration:87});
  // The list says free but the chapter detail restates paid: never served.
  const leak = await getSerealPlayback(seriesPath, 1, apiFixture({chapterDetail: chapterDetailJson({feeType:1, lockStatus:2, playUrl})}));
  assert.equal(leak.error, 'source_locked');
  const paid = await getSerealPlayback(seriesPath, 13, apiFixture());
  assert.equal(paid.error, 'source_locked');
  assert.equal((await getSerealPlayback(seriesPath, 99, apiFixture())).error, 'episode_not_found');
  assert.equal((await getSerealPlayback('/reel-shorts/x', 1, apiFixture())).error, 'invalid_path');
  assert.equal((await getSerealPlayback(seriesPath, 0, apiFixture())).error, 'invalid_episode');
});
test('detail fails closed when the source api errors', async () => {
  const failing = async () => new Response(JSON.stringify({code:'ERR', message:'no'}), {status:200});
  assert.equal((await getSerealDetail(seriesPath, failing)).error, 'provider_empty_or_changed');
  const down = async () => new Response('gone', {status:503});
  assert.equal((await getSerealDetail(seriesPath, down)).error, 'provider_unavailable');
  assert.equal((await getSerealDetail(seriesPath, apiFixture())).error, undefined);
});
test('catalog pages are merged, deduplicated and shaped', async () => {
  const page = index => ({code:'00000', data:{records:[
    {id:contentId, contentName:'My L.A. Fireman', contentCoverUrl:'https://static.serealshort.com/new-media/prod/content/cover/a.jpg', chapterNum:53},
    {id:'435504091817582592', contentName:'Freezer', contentCoverUrl:'https://evil.example/b.jpg'},
    ...(index === 1 ? [{id:contentId, contentName:'Duplicate'}] : []),
  ]}});
  const result = parseSerealList([page(0), page(1)]);
  assert.equal(result.items.length, 2);
  assert.equal(result.items[0].sourceUrl, 'https://www.sereal.com/reel-shorts/' + contentId + '/1/');
  assert.equal(result.items[0].episodeCount, 53);
  assert.equal('coverUrl' in result.items[1], false);
  assert.equal('episodeCount' in result.items[1], false);
  assert.equal(parseSerealList([]).error, 'provider_empty_or_changed');
  assert.equal(parseSerealList([{code:'ERR'}]).error, 'provider_empty_or_changed');
});
test('the catalog stops paginating on short pages', async () => {
  const seen = [];
  const fetcher = async url => {
    seen.push(url);
    const index = Number(new URL(url).searchParams.get('pageIndex'));
    const records = index === 1 ? Array.from({length:20}, (_, i) => ({id:'7' + String(i).padStart(18, '0'), contentName:'T' + i})) : Array.from({length:7}, (_, i) => ({id:'8' + String(i).padStart(18, '0'), contentName:'U' + i}));
    return new Response(JSON.stringify({code:'00000', data:{records, hasMore:false}}));
  };
  const result = await getSerealCatalog(fetcher);
  assert.equal(result.items.length, 27);
  assert.equal(seen.length, 2);
  assert.ok(seen[0].endsWith('pageIndex=1&pageSize=20'));
  assert.ok(seen[1].endsWith('pageIndex=2&pageSize=20'));
});
test('worker routes map sereal access states to status codes', async () => {
  const old = globalThis.fetch;
  globalThis.fetch = async url => {
    if (url.startsWith('https://web-api.serealplus.com/content/video/chapter/list?')) return new Response(JSON.stringify(chaptersJson));
    if (url.startsWith('https://web-api.serealplus.com/content/video/chapter/detail?')) return new Response(JSON.stringify(chapterDetailJson()));
    if (url.startsWith('https://web-api.serealplus.com/content/video/detail?')) return new Response(JSON.stringify(seriesJson));
    if (url.startsWith('https://web-api.serealplus.com/content/video/list?')) return new Response(JSON.stringify({code:'00000', data:{records:[{id:contentId, contentName:'My L.A. Fireman', contentCoverUrl:'https://static.serealshort.com/new-media/prod/content/cover/a.jpg', chapterNum:53}]}}));
    throw Error('unexpected ' + url);
  };
  try {
    const ok = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/playback?path=' + encodeURIComponent(seriesPath) + '&episode=1'), {}, {});
    assert.equal(ok.status, 200);
    const body = await ok.json();
    assert.equal(body.provider, 'sereal');
    assert.equal(body.url, playUrl);
    const paid = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/playback?path=' + encodeURIComponent(seriesPath) + '&episode=13'), {}, {});
    assert.equal(paid.status, 403);
    const detail = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/detail?path=' + encodeURIComponent(seriesPath)), {}, {});
    assert.equal(detail.status, 200);
    assert.equal((await detail.json()).episodes.length, 2);
    const catalog = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/catalog'), {}, {});
    assert.equal(catalog.status, 200);
    assert.equal((await catalog.json()).items.length, 1);
    const invalid = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/detail?path=bad'), {}, {});
    assert.equal(invalid.status, 400);
    const post = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/sereal/playback?path=' + encodeURIComponent(seriesPath) + '&episode=1', {method:'POST'}), {}, {});
    assert.equal(post.status, 405);
  } finally { globalThis.fetch = old; }
});
