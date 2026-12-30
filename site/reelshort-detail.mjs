// Public ReelShort pages only: the book page supplies chapter metadata and the
// official episode page supplies its stream. Paid chapters are delegated to the
// source — a stream URL found in SSR is never treated as entitlement for them.
import { parseReelshortDetail, parseReelshortEpisode } from './reelshort-reference.mjs';
const ORIGIN = 'https://www.reelshort.com';
const MAX = 2_000_000;

function validPath(path) {
  if (typeof path !== 'string' || path.length > 100 || /[?#\\\x00-\x1f%]/.test(path)) return null;
  const m = /^\/(id\/)?movie\/([0-9a-f]{24})\/?$/i.exec(path);
  return m ? {bookId:m[2], prefix:m[1] ? '/id' : ''} : null;
}
async function fetchPage(target, fetcher, signal) {
  let next = target, r;
  for (let i = 0; i <= 3; i++) {
    r = await fetcher(next, {headers:{Accept:'text/html'}, redirect:'manual', signal});
    if (![301,302,303,307,308].includes(r.status)) break;
    if (i === 3 || !r.headers.get('location')) return {error:'provider_redirect_invalid'};
    const dest = new URL(r.headers.get('location'), next);
    if (dest.origin !== ORIGIN || dest.username || dest.password) return {error:'provider_redirect_external'};
    next = dest.href;
  }
  if (!r.ok) return [401,403,429].includes(r.status) ? {error:'source_refused',upstreamStatus:r.status} : {error:'provider_unavailable'};
  if (!r.body) return {error:'provider_unavailable'};
  if (Number(r.headers.get('content-length') || 0) > MAX) return {error:'provider_response_too_large'};
  const reader = r.body.getReader(), chunks = []; let size = 0;
  for (;;) { const {done,value} = await reader.read(); if (done) break; size += value.byteLength; if (size > MAX) { await reader.cancel(); return {error:'provider_response_too_large'}; } chunks.push(value); }
  const bytes = new Uint8Array(size); let pos = 0; for (const c of chunks) { bytes.set(c, pos); pos += c.byteLength; }
  return {text:new TextDecoder().decode(bytes)};
}
function bookPage(target) { return ORIGIN + target.prefix + '/movie/' + target.bookId; }
function episodePage(target, number, chapterId) { return ORIGIN + target.prefix + '/episodes/episode-' + number + '-show-' + target.bookId + '-' + chapterId; }
export async function getReelshortDetail(path, fetcher=fetch) {
  const target = validPath(path); if (!target) return {error:'invalid_path'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const page = await fetchPage(bookPage(target), fetcher, controller.signal);
    if (page.error) return page;
    const result = parseReelshortDetail(page.text, target.bookId);
    if (result.error) return result;
    // The source chapter id is the episode identity clients already validate.
    result.episodes = result.episodes.map(({number, chapterId, locked}) => ({originalId:chapterId, number, locked}));
    return result;
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
export async function getReelshortPlayback(path, number, fetcher=fetch) {
  const target = validPath(path);
  if (!target) return {error:'invalid_path'};
  if (!Number.isSafeInteger(number) || number < 1 || number > 10000) return {error:'invalid_episode'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const book = await fetchPage(bookPage(target), fetcher, controller.signal);
    if (book.error) return book;
    const detail = parseReelshortDetail(book.text, target.bookId);
    if (detail.error) return detail;
    const episode = detail.episodes.find(e => e.number === number);
    if (!episode) return {error:'episode_not_found'};
    if (episode.locked === true) return {error:'source_locked'};
    if (episode.locked !== false) return {error:'access_unknown'};
    const page = await fetchPage(episodePage(target, number, episode.chapterId), fetcher, controller.signal);
    if (page.error) return page;
    const media = parseReelshortEpisode(page.text, {bookId:target.bookId, chapterId:episode.chapterId, number});
    if (!media || media.error === 'provider_identity_mismatch' || media.error === 'invalid_episode') return {error:'provider_empty_or_changed'};
    if (media.error) return media;
    // The episode page restates the paid boundary; a paid chapter is never served
    // even when its SSR happens to contain a stream URL.
    if (media.access === 'paid') return {error:'source_locked'};
    if (media.access !== 'free') return {error:'access_unknown'};
    if (media.format !== 'hls' && media.format !== 'mp4') return {error:'video_unavailable'};
    return {provider:'reelshort', originalId:target.bookId, episodeId:episode.chapterId, number, url:media.videoUrl, format:media.format, duration:media.duration};
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
