// Public MoboReels pages only. The drama page lists episodes with the source's
// own isFree/isLock flags; playback reads the official episode page, whose
// signed MP4 requires a Referer the worker relay supplies. Locked episodes are
// delegated to the source — no media found on any page is treated as entitlement.
import { parseMoboreelsDrama, parseMoboreelsEpisode } from './moboreels-reference.mjs';
const ORIGIN = 'https://www.moboreels.com';
const MAX = 2_000_000;

function validPath(path) {
  if (typeof path !== 'string' || path.length > 200 || /[?#\\\x00-\x1f%]/.test(path)) return null;
  const m = /^\/(id\/)?drama\/[a-z0-9%-]{1,150}?([0-9]{6,21})\/?$/i.exec(path);
  return m ? {seriesId:m[2]} : null;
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
  if (!r.ok || !r.body) return {error:'provider_unavailable'};
  if (Number(r.headers.get('content-length') || 0) > MAX) return {error:'provider_response_too_large'};
  const reader = r.body.getReader(), chunks = []; let size = 0;
  for (;;) { const {done,value} = await reader.read(); if (done) break; size += value.byteLength; if (size > MAX) { await reader.cancel(); return {error:'provider_response_too_large'}; } chunks.push(value); }
  const bytes = new Uint8Array(size); let pos = 0; for (const c of chunks) { bytes.set(c, pos); pos += c.byteLength; }
  return {text:new TextDecoder().decode(bytes)};
}
// The official episode link is taken from the drama page HTML, never constructed,
// and must belong to the requested series.
function episodeHref(dramaHtml, seriesId, number) {
  const wanted = String(number).padStart(2, '0');
  const pattern = new RegExp(`href="(/(?:id/)?episode/[a-z0-9%-]{1,150}?-${seriesId}-${wanted})"`, 'i');
  const m = dramaHtml.match(pattern);
  return m ? m[1] : null;
}
async function dramaPage(target, fetcher, signal) {
  const page = await fetchPage(ORIGIN + target, fetcher, signal);
  if (page.error) return page;
  const detail = parseMoboreelsDrama(page.text);
  return detail.error ? detail : {detail, text: page.text};
}
export async function getMoboreelsDetail(path, fetcher=fetch) {
  const target = validPath(path); if (!target) return {error:'invalid_path'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const page = await dramaPage(path, fetcher, controller.signal);
    if (page.error) return page;
    return {provider:'moboreels', originalId:target.seriesId, ...page.detail};
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
export async function getMoboreelsPlayback(path, number, fetcher=fetch) {
  const target = validPath(path);
  if (!target) return {error:'invalid_path'};
  if (!Number.isSafeInteger(number) || number < 1 || number > 10000) return {error:'invalid_episode'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const page = await dramaPage(path, fetcher, controller.signal);
    if (page.error) return page;
    const episode = page.detail.episodes.find(e => e.number === number);
    if (!episode) return {error:'episode_not_found'};
    if (episode.locked === true) return {error:'source_locked'};
    if (episode.locked !== false) return {error:'access_unknown'};
    const href = episodeHref(page.text, target.seriesId, number);
    if (!href) return {error:'provider_empty_or_changed'};
    const epPage = await fetchPage(ORIGIN + href, fetcher, controller.signal);
    if (epPage.error) return epPage;
    const media = parseMoboreelsEpisode(epPage.text, {episodeId:episode.originalId, number});
    if (!media || media.error === 'provider_identity_mismatch' || media.error === 'invalid_episode') return {error:'provider_empty_or_changed'};
    if (media.error) return media;
    // The episode page restates the lock flags; a stream found on a locked
    // episode page is never treated as entitlement.
    if (media.access === 'paid') return {error:'source_locked'};
    if (media.access !== 'free') return {error:'access_unknown'};
    if (!media.url || media.format !== 'mp4') return {error:'video_unavailable'};
    return {provider:'moboreels', originalId:target.seriesId, episodeId:episode.originalId, number, url:media.url, format:media.format, ...(media.duration ? {duration:media.duration} : {})};
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
