import test from 'node:test';
import assert from 'node:assert/strict';
import { getMoboreelsDetail, getMoboreelsPlayback } from '../moboreels-detail.mjs';
import { handleMoboreelsMedia } from '../moboreels-proxy.mjs';
import worker from '../worker.mjs';

const seriesId = '293860322';
const dramaPath = '/drama/alphas-hidden-heir-' + seriesId;
const ep1 = '238528961018880867', ep9 = '238528961018880881';
const signedMedia = 'https://overseas-video.cdreader.com/008774d6vodsgp1490802114/f0.mp4?t=6b34b784&us=15a2cb7fd1444494851b84989791c8db&whref=*.bestreels.net&sign=abc';

// Drama page: og metadata plus the payload episode list (ep1 free, ep9 paid).
function dramaPage({ ep1Free = true, ep9Free = false } = {}) {
  const body = `list:[{episId:"${ep1}",episNum:1,isFree:${ep1Free ? '!0' : '!1'},isLock:${ep1Free ? '!1' : '!0'}},{episId:"${ep9}",episNum:9,isFree:${ep9Free ? '!0' : '!1'},isLock:${ep9Free ? '!1' : '!0'}}];`;
  return `<html><head><meta  property="og:title" content="Alpha&#x27;s Hidden Heir Full Movie - 60 Episodes - MoboReels"/><meta  property="og:description" content="A werewolf romance"/><meta  property="og:image" content="https://video-cdn3.cdreader.com//backend/cover.webp"/></head><body><a href="/episode/alphas-hidden-heir-${seriesId}-01">1</a><a href="/episode/alphas-hidden-heir-${seriesId}-09">9</a><script>window.__NUXT__=(function(a){${body}}("x"));</script></body></html>`;
}
function episodePage({ idStr, num, free, media = signedMedia } = {}) {
  const mediaField = media === null ? '' : `,mediaUrl:"${media.replace(/:/g, '\\u003A').replace(/\//g, '\\u002F')}"`;
  return `<html><script>window.__NUXT__=(function(a){detail:{episIdStr:"${idStr}",episNum:${num},isFree:${free ? '!0' : '!1'},isLock:${free ? '!1' : '!0'},duration:112${mediaField}};}("x"));</script></html>`;
}
function fetcher(responses) {
  const seen = [];
  const f = async (url, init) => {
    seen.push({url, init});
    const hit = responses.find(([pattern]) => url === pattern);
    if (!hit) throw Error('unexpected fetch ' + url);
    return hit[1]();
  };
  f.seen = seen;
  return f;
}
test('detail maps the source episode list onto provider identities', async () => {
  const f = fetcher([['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage())]]);
  const result = await getMoboreelsDetail(dramaPath, f);
  assert.equal(result.provider, 'moboreels');
  assert.equal(result.originalId, seriesId);
  assert.equal(result.title, "Alpha's Hidden Heir");
  assert.deepEqual(result.episodes, [{originalId:ep1, number:1, locked:false}, {originalId:ep9, number:9, locked:true}]);
});
test('playback serves a free episode from its official episode page', async () => {
  const f = fetcher([
    ['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage())],
    [`https://www.moboreels.com/episode/alphas-hidden-heir-${seriesId}-01`, () => new Response(episodePage({idStr:ep1, num:1, free:true}))],
  ]);
  const result = await getMoboreelsPlayback(dramaPath, 1, f);
  assert.deepEqual(result, {provider:'moboreels', originalId:seriesId, episodeId:ep1, number:1, url:signedMedia, format:'mp4', duration:112});
});
test('locked and unknown episodes never reach the episode page', async () => {
  const locked = fetcher([['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage())]]);
  assert.equal((await getMoboreelsPlayback(dramaPath, 9, locked)).error, 'source_locked');
  assert.equal(locked.seen.length, 1);
  const unknownPage = dramaPage().replace(`{episId:"${ep1}",episNum:1,isFree:!0,isLock:!1}`, `{episId:"${ep1}",episNum:1}`);
  const unknown = fetcher([['https://www.moboreels.com' + dramaPath, () => new Response(unknownPage)]]);
  assert.equal((await getMoboreelsPlayback(dramaPath, 1, unknown)).error, 'access_unknown');
  assert.equal(unknown.seen.length, 1);
});
test('a stream on an episode page that restates its own lock is never served', async () => {
  // The drama page marks ep1 free, but the official episode page says locked and
  // still carries a signed URL; the leak must not become entitlement.
  const f = fetcher([
    ['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage())],
    [`https://www.moboreels.com/episode/alphas-hidden-heir-${seriesId}-01`, () => new Response(episodePage({idStr:ep1, num:1, free:false}))],
  ]);
  assert.equal((await getMoboreelsPlayback(dramaPath, 1, f)).error, 'source_locked');
});
test('episode identity mismatches and missing links fail closed', async () => {
  const mismatch = fetcher([
    ['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage())],
    [`https://www.moboreels.com/episode/alphas-hidden-heir-${seriesId}-01`, () => new Response(episodePage({idStr:ep9, num:1, free:true}))],
  ]);
  assert.equal((await getMoboreelsPlayback(dramaPath, 1, mismatch)).error, 'provider_empty_or_changed');
  const noLink = fetcher([['https://www.moboreels.com' + dramaPath, () => new Response(dramaPage().replace(`<a href="/episode/alphas-hidden-heir-${seriesId}-01">1</a>`, ''))]]);
  assert.equal((await getMoboreelsPlayback(dramaPath, 1, noLink)).error, 'provider_empty_or_changed');
});
test('invalid paths and episodes fail without upstream requests', async () => {
  const f = async () => {throw Error('unexpected')};
  assert.equal((await getMoboreelsDetail('https://evil.example/drama/x-1234567', f)).error, 'invalid_path');
  assert.equal((await getMoboreelsDetail('/drama/x', f)).error, 'invalid_path');
  assert.equal((await getMoboreelsPlayback(dramaPath, 0, f)).error, 'invalid_episode');
  assert.equal((await getMoboreelsPlayback('/episode/alphas-1-01', 1, f)).error, 'invalid_path');
  assert.equal((await getMoboreelsPlayback(dramaPath, 100001, f)).error, 'invalid_episode');
});
test('worker routes map access states and hand clients the relay url', async () => {
  const old = globalThis.fetch;
  globalThis.fetch = async url => {
    if (url === 'https://www.moboreels.com' + dramaPath) return new Response(dramaPage());
    if (url === `https://www.moboreels.com/episode/alphas-hidden-heir-${seriesId}-01`) return new Response(episodePage({idStr:ep1, num:1, free:true}));
    if (url === signedMedia) return new Response(new Uint8Array([0,0,0,32,102,116,121,112]), {status:206, headers:{'content-type':'video/mp4','content-range':'bytes 0-7/7562797','content-length':'8','accept-ranges':'bytes'}});
    throw Error('unexpected ' + url);
  };
  try {
    const ok = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/moboreels/playback?path=' + encodeURIComponent(dramaPath) + '&episode=1'), {}, {});
    assert.equal(ok.status, 200);
    const body = await ok.json();
    assert.equal(body.provider, 'moboreels');
    assert.equal(body.format, 'mp4');
    assert.equal(body.url, 'https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=1');
    const locked = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/moboreels/playback?path=' + encodeURIComponent(dramaPath) + '&episode=9'), {}, {});
    assert.equal(locked.status, 403);
    const invalid = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/moboreels/detail?path=nope'), {}, {});
    assert.equal(invalid.status, 400);
    const detail = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/moboreels/detail?path=' + encodeURIComponent(dramaPath)), {}, {});
    assert.equal(detail.status, 200);
    const relay = await worker.fetch(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=1', {headers:{Range:'bytes=0-7'}}), {}, {});
    assert.equal(relay.status, 206);
    assert.equal(relay.headers.get('content-type'), 'video/mp4');
    assert.equal(relay.headers.get('content-range'), 'bytes 0-7/7562797');
    assert.equal(new Uint8Array(await relay.arrayBuffer()).length, 8);
  } finally { globalThis.fetch = old; }
});
test('the relay forwards range with the source referer and refuses what it must', async () => {
  const requests = [];
  const media = signedMedia;
  const fetcher = async (url, init) => {
    requests.push({url, init});
    if (url === 'https://www.moboreels.com' + dramaPath) return new Response(dramaPage());
    if (url === `https://www.moboreels.com/episode/alphas-hidden-heir-${seriesId}-01`) return new Response(episodePage({idStr:ep1, num:1, free:true}));
    if (url === media) return new Response(new Uint8Array([1,2,3]), {status:206, headers:{'content-type':'video/mp4','content-range':'bytes 0-2/3'}});
    throw Error('unexpected ' + url);
  };
  const relayed = await handleMoboreelsMedia(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=1', {headers:{Range:'bytes=0-2'}}), fetcher);
  assert.equal(relayed.status, 206);
  const mediaCall = requests.find(r => r.url === media);
  assert.equal(mediaCall.init.headers.Referer, 'https://www.moboreels.com/');
  assert.equal(mediaCall.init.headers.Range, 'bytes=0-2');
  const locked = await handleMoboreelsMedia(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=9'), fetcher);
  assert.equal(locked.status, 403);
  const badPath = await handleMoboreelsMedia(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=javascript:alert(1)&episode=1'), fetcher);
  assert.equal(badPath.status, 400);
  const badEpisode = await handleMoboreelsMedia(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=0'), fetcher);
  assert.equal(badEpisode.status, 400);
  const head = await handleMoboreelsMedia(new Request('https://cinvo.example/api/v1/providers/moboreels/media?path=' + encodeURIComponent(dramaPath) + '&episode=1', {method:'HEAD'}), fetcher);
  assert.equal(head.status, 405);
});
