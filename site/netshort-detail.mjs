// Public metadata and the initial episode URL when the source explicitly marks it unlocked.
const ORIGIN = 'https://netshort.com';
const MAX_BYTES = 2_000_000;

function readObject(text, start) {
  if (text[start] !== '{') return null;
  let depth = 0, quoted = false, escaped = false;
  for (let i = start; i < text.length; i++) {
    const c = text[i];
    if (quoted) { if (escaped) escaped = false; else if (c === '\\') escaped = true; else if (c === '"') quoted = false; continue; }
    if (c === '"') quoted = true;
    else if (c === '{') depth++;
    else if (c === '}' && --depth === 0) { try { return JSON.parse(text.slice(start, i + 1)); } catch { return null; } }
  }
  return null;
}
export function parseNetshortDetail(html, expectedId) {
  if (typeof html !== 'string' || html.length > MAX_BYTES || !/^[0-9]{1,30}$/.test(expectedId)) return null;
  const scripts = /self\.__next_f\.push\((\[[\s\S]*?\])\)<\/script>/g;
  let m;
  while ((m = scripts.exec(html)) !== null) {
    let entry; try { entry = JSON.parse(m[1]); } catch { continue; }
    const text = Array.isArray(entry) && typeof entry[1] === 'string' ? entry[1] : '';
    const marker = '"shortPlayDetailVo":'; let pos = -1;
    while ((pos = text.indexOf(marker, pos + 1)) !== -1) {
      const obj = readObject(text, pos + marker.length);
      if (!obj || String(obj.shortPlayId) !== expectedId || !Array.isArray(obj.videoEpisodeInfos)) continue;
      const episodes = [], seen = new Set();
      for (const ep of obj.videoEpisodeInfos.slice(0, 1000)) {
        const id = String(ep?.episodeId ?? ''), number = ep?.episodeNo;
        if (!/^[0-9]{1,30}$/.test(id) || !Number.isSafeInteger(number) || number < 1 || seen.has(id)) continue;
        seen.add(id); episodes.push({originalId:id, number, locked:typeof ep.isLock === 'boolean' ? ep.isLock : null});
      }
      if (!episodes.length || typeof obj.shortPlayName !== 'string') return null;
      const result = {provider:'netshort', originalId:expectedId, title:obj.shortPlayName.slice(0,240), synopsis:typeof obj.shotIntroduce === 'string' ? obj.shotIntroduce.slice(0,4000) : '', episodes};
      // Language variants are separate source identities, linked only when the source provides the mapping.
      const indonesian=obj.languageDetail?.id_ID?.value1;
      if(typeof indonesian==='string' && /^\/id\/episode\/[a-z0-9-]{1,200}-[0-9]{1,30}$/i.test(indonesian)) result.indonesianPath=indonesian;
      // The source includes a voucher only for its initially selected episode. Do not infer access.
      const marker2 = '"initialCurrentEpisodeInfo":', start = text.indexOf(marker2);
      const initial = start < 0 ? null : readObject(text, start + marker2.length);
      const episode = episodes.find(e => e.originalId === String(initial?.episodeId ?? '') && e.number === initial?.episodeNo);
      if (episode?.locked === false && initial?.isLock === false && typeof initial.playVoucher === 'string') {
        try {
          const u = new URL(initial.playVoucher);
          if (u.protocol === 'https:' && u.hostname === 'cfcdn.netshort.com' && !u.port && !u.username && !u.password) {
            const subtitles=[],seenLang=new Set();
            for (const sub of Array.isArray(initial.subtitleList) ? initial.subtitleList.slice(0,40) : []) {
              const lang=typeof sub?.subtitleLanguage==='string'?sub.subtitleLanguage.replace('_','-'):'';
              if (sub?.format!=='webvtt' || !/^[a-z]{2,3}(?:-[A-Z]{2})?$/.test(lang) || seenLang.has(lang)) continue;
              try { const track=new URL(sub.url);if(track.protocol!=='https:'||track.hostname!=='cfcdn.netshort.com'||track.port||track.username||track.password)continue;seenLang.add(lang);subtitles.push({language:lang,url:track.href}); } catch {}
            }
            result.playback = {originalId:episode.originalId, url:u.href, subtitles};
          }
        } catch {}
      }
      return result;
    }
  }
  return null;
}
export async function getNetshortDetail(path, fetcher = fetch, requestedEpisode = null) {
  const match = typeof path === 'string' && /^\/(?:id\/)?episode\/[a-z0-9-]{1,200}-([0-9]{1,30})\/?$/i.exec(path);
  if (!match) return {error:'invalid_path'};
  const controller = new AbortController(); const timer = setTimeout(() => controller.abort(), 10000);
  try {
    let url = ORIGIN + path.replace(/\/$/,'') + (requestedEpisode === null ? '' : '-ep-' + requestedEpisode), r;
    for (let i=0; i<=3; i++) {
      r = await fetcher(url, {redirect:'manual', signal:controller.signal, headers:{Accept:'text/html'}});
      if (![301,302,303,307,308].includes(r.status)) break;
      if (i === 3 || !r.headers.get('location')) return {error:'provider_redirect_invalid'};
      const next = new URL(r.headers.get('location'), url);
      if (next.origin !== ORIGIN || next.username || next.password) return {error:'provider_redirect_external'};
      url = next.href;
    }
    if (!r.ok || !r.body) return {error:'provider_unavailable'};
    if (Number(r.headers.get('content-length') || 0) > MAX_BYTES) return {error:'provider_response_too_large'};
    const reader = r.body.getReader(), chunks = []; let size = 0;
    for (;;) { const {done,value} = await reader.read(); if (done) break; size += value.byteLength; if (size > MAX_BYTES) { await reader.cancel(); return {error:'provider_response_too_large'}; } chunks.push(value); }
    const bytes = new Uint8Array(size); let p = 0; for (const c of chunks) {bytes.set(c,p); p += c.length;}
    return parseNetshortDetail(new TextDecoder().decode(bytes), match[1]) || {error:'provider_empty_or_changed'};
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}

// Check source access on the original page before requesting a specific episode page.
export async function getNetshortPlayback(path, number, fetcher=fetch) {
  if (!Number.isSafeInteger(number) || number < 1 || number > 1000) return {error:'invalid_episode'};
  const detail=await getNetshortDetail(path,fetcher);
  if (detail.error) return detail;
  const episode=detail.episodes.find(e=>e.number===number);
  if (!episode) return {error:'episode_not_found'};
  if (episode.locked===true) return {error:'source_locked'};
  if (episode.locked!==false) return {error:'access_unknown'};
  const page=detail.playback?.originalId===episode.originalId ? detail : await getNetshortDetail(path,fetcher,number);
  if (page.error) return page;
  const scoped=page.episodes.find(e=>e.originalId===episode.originalId && e.number===number);
  if (scoped?.locked!==false || page.playback?.originalId!==episode.originalId) return {error:'video_unavailable'};
  return {provider:'netshort',originalId:detail.originalId,episodeId:episode.originalId,number,url:page.playback.url,subtitles:page.playback.subtitles};
}
