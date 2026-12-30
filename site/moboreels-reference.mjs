// Parsers for MoboReels public pages. The drama page carries series metadata in
// meta tags and the episode list in the Nuxt 2 payload; the episode page carries
// its own media in a flat detail object. Lock state comes only from the source's
// explicit isFree/isLock flags — never inferred from media presence.
import { parseNuxtPayload, payloadValue, unescapeNuxt } from './moboreels-nuxt.mjs';

const MAX_EPISODES = 1000;
const ID_PATTERN = /^[0-9]{9,21}$/;

function decodeEntities(text) {
  const named = {amp:'&',lt:'<',gt:'>',quot:'"',apos:"'",nbsp:' '};
  return text.replace(/&(#x[0-9a-f]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);/gi, (original, entity) => {
    if (entity[0] !== '#') return named[entity.toLowerCase()] ?? original;
    const hex = entity[1]?.toLowerCase() === 'x';
    const value = Number.parseInt(entity.slice(hex ? 2 : 1), hex ? 16 : 10);
    return Number.isInteger(value) && value > 0 && value <= 0x10ffff && !(value >= 0xd800 && value <= 0xdfff) ? String.fromCodePoint(value) : original;
  });
}
function metaContent(html, key) {
  const m = html.match(new RegExp(`<meta\\s+property="${key}"\\s+content="([^"]*)"`, 'i')) || html.match(new RegExp(`<meta\\s+content="([^"]*)"\\s+property="${key}"`, 'i'));
  return m ? decodeEntities(m[1]).replace(/\s+/g, ' ').trim() : null;
}
// Use only the provider's declared language relations; never match translated titles by name.
export function parseMoboreelsLanguagePaths(html) {
  const paths = {};
  for (const tag of html.match(/<link\b[^>]*>/gi) || []) {
    const attrs = Object.fromEntries([...tag.matchAll(/\b(rel|href|hreflang)\s*=\s*["']([^"']*)["']/gi)].map(m => [m[1].toLowerCase(), decodeEntities(m[2])]));
    const lang = (attrs.hreflang || '').toLowerCase();
    if (!['id','en'].includes(lang) || !(attrs.rel || '').toLowerCase().split(/\s+/).includes('alternate') || paths[lang]) continue;
    try {
      const url = new URL(attrs.href);
      if (url.origin !== 'https://www.moboreels.com' || url.username || url.password || url.port || url.search || url.hash || !/^\/(?:id\/)?drama\/[a-z0-9-]{1,150}-[0-9]{6,21}\/?$/i.test(url.pathname)) continue;
      paths[lang] = url.pathname;
    } catch {}
  }
  return paths;
}
// Lock decision: only the source's explicit flags. Absent flags are unknown.
export function episodeAccess(isFree, isLock) {
  if (isLock === true) return 'paid';
  if (isFree === true) return 'free';
  return 'unknown';
}
function bracketMatched(body, openIndex) {
  // openIndex points at '[' or '{'; returns the index just past its match, or -1.
  let depth = 0, instr = false;
  for (let i = openIndex; i < body.length; i++) {
    const ch = body[i];
    if (instr) { if (ch === '\\') { i++; continue; } if (ch === '"') instr = false; }
    else { if (ch === '"') instr = true; else if (ch === '[' || ch === '{') depth++; else if (ch === ']' || ch === '}') { depth--; if (depth === 0) return i + 1; } }
  }
  return -1;
}
// The drama page payload stores episodes in a list:[{episId,episNum,isFree,isLock,...}]
// array. episId there is the string form (episIdStr on the episode page) — the
// numeric episId loses precision above 2^53 and is never used as identity.
export function parseMoboreelsEpisodeList(html) {
  const payload = parseNuxtPayload(html);
  if (!payload) return {error:'provider_empty_or_changed'};
  let search = 0;
  for (;;) {
    const at = payload.body.indexOf('list:[', search);
    if (at < 0) break;
    search = at + 5;
    const end = bracketMatched(payload.body, at + 4);
    if (end < 0) break;
    const items = parseListItems(payload.body.slice(at + 5, end - 1), payload.values);
    if (items.length) return {episodes: items};
  }
  return {error:'provider_empty_or_changed'};
}
function parseListItems(src, values) {
  const items = [];
  let search = 0;
  const field = /(episId|episNum|isFree|isLock):("(?:[^"\\]|\\.)*"|[a-zA-Z_$][\w$]*|!0|!1|true|false|-?\d+\.?\d*)/g;
  while (items.length < MAX_EPISODES) {
    const open = src.indexOf('{', search);
    if (open < 0) break;
    const close = bracketMatched(src, open);
    if (close < 0) break;
    const object = src.slice(open, close);
    search = close;
    const found = {};
    let m;
    field.lastIndex = 0;
    while ((m = field.exec(object))) found[m[1]] = payloadValue(values, m[2]);
    const id = typeof found.episId === 'string' ? found.episId : null;
    const number = found.episNum;
    if (!id || !ID_PATTERN.test(id) || !Number.isSafeInteger(number) || number < 1 || number > 10000) continue;
    items.push({episodeId:id, number, isFree:found.isFree, isLock:found.isLock});
  }
  items.sort((a, b) => a.number - b.number);
  return items;
}
export function parseMoboreelsDrama(html) {
  if (typeof html !== 'string' || html.length < 200) return {error:'provider_empty_or_changed'};
  const title = metaContent(html, 'og:title');
  if (!title) return {error:'provider_empty_or_changed'};
  const cleaned = title.replace(/\s*-\s*MoboReels\s*$/i, '').replace(/\s*-\s*\d+\s+Episodes?\s*$/i, '').replace(/\s*Full Movie$/i, '').replace(/\s*Manga Drama Semua Episode$/i, '').replace(/\s*Semua Episode$/i, '').trim();
  const result = {title: cleaned};
  const languagePaths = parseMoboreelsLanguagePaths(html);
  if (Object.keys(languagePaths).length) result.languagePaths = languagePaths;
  const description = metaContent(html, 'og:description');
  if (description && description.length <= 2000) result.synopsis = description;
  const image = metaContent(html, 'og:image');
  if (image) { try { const u = new URL(image); if (u.protocol === 'https:' && u.hostname === 'video-cdn3.cdreader.com' && !u.username && !u.password && !u.port) result.coverUrl = u.href; } catch {} }
  const list = parseMoboreelsEpisodeList(html);
  if (list.error) return list;
  result.episodes = list.episodes.map(({episodeId, number, isFree, isLock}) => ({originalId:episodeId, number, locked: episodeAccess(isFree, isLock) === 'paid' ? true : episodeAccess(isFree, isLock) === 'free' ? false : null}));
  return result;
}
// The episode page detail object. mediaUrl is the source-signed MP4; the m3u8
// variant is ignored because its playlist would reference segments the relay
// cannot authorize.
export function parseMoboreelsEpisode(html, expected) {
  if (typeof html !== 'string' || !expected || typeof expected.episodeId !== 'string' || !ID_PATTERN.test(expected.episodeId) || !Number.isSafeInteger(expected.number) || expected.number < 1 || expected.number > 10000) return {error:'invalid_episode'};
  const payload = parseNuxtPayload(html);
  if (!payload) return {error:'provider_empty_or_changed'};
  const at = payload.body.indexOf('detail:{');
  if (at < 0) return {error:'provider_empty_or_changed'};
  const end = bracketMatched(payload.body, at + 7);
  if (end < 0) return {error:'provider_empty_or_changed'};
  const object = payload.body.slice(at + 7, end - 1);
  const found = {};
  const field = /(episIdStr|episNum|isFree|isLock|duration|mediaUrl|m3u8Url):("(?:[^"\\]|\\.)*"|[a-zA-Z_$][\w$]*|!0|!1|true|false|null|undefined|-?\d+\.?\d*)/g;
  let m;
  while ((m = field.exec(object))) found[m[1]] = payloadValue(payload.values, m[2]);
  const episodeId = typeof found.episIdStr === 'string' ? found.episIdStr : null;
  if (!episodeId || !ID_PATTERN.test(episodeId)) return {error:'provider_empty_or_changed'};
  if (episodeId !== expected.episodeId || found.episNum !== expected.number) return {error:'provider_identity_mismatch'};
  const result = {access: episodeAccess(found.isFree, found.isLock)};
  if (Number.isSafeInteger(found.duration) && found.duration > 0 && found.duration < 36000) result.duration = found.duration;
  if (typeof found.mediaUrl === 'string') {
    try {
      const u = new URL(unescapeNuxt(found.mediaUrl));
      if (u.protocol === 'https:' && /\.cdreader\.com$/.test(u.hostname) && !u.username && !u.password && !u.port && u.pathname.toLowerCase().endsWith('.mp4')) {
        result.url = u.href;
        result.format = 'mp4';
      }
    } catch {}
  }
  return result;
}
