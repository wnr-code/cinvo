// Sereal+ public API (the same endpoints its own web player uses, unauthenticated).
// Free chapters (feeType 0) carry a playUrl; paid chapters carry none. Lock state
// comes only from the source's explicit feeType/lockStatus — never inferred.
const API = 'https://web-api.serealplus.com';
const MAX_BODY = 2_000_000;
const MAX_RECORDS = 2000;

export function validContentId(path) {
  if (typeof path !== 'string' || path.length > 200 || /[?#\\\x00-\x1f%]/.test(path)) return null;
  const m = /^\/reel-shorts\/[a-z0-9%-]{0,150}?([0-9]{9,21})(?:\/[0-9]{1,4})?\/?$/i.exec(path);
  return m ? m[1] : null;
}
async function apiFetch(pathname, params, fetcher, signal) {
  const url = new URL(API + pathname);
  for (const [k, v] of Object.entries(params)) url.searchParams.set(k, v);
  const r = await fetcher(url.href, {headers:{Accept:'application/json'}, redirect:'manual', signal});
  if (!r.ok || !r.body) return {error:'provider_unavailable'};
  if (Number(r.headers.get('content-length') || 0) > MAX_BODY) return {error:'provider_response_too_large'};
  const text = await r.text();
  if (text.length > MAX_BODY) return {error:'provider_response_too_large'};
  try { return {json: JSON.parse(text)}; } catch { return {error:'provider_empty_or_changed'}; }
}
function body(json) {
  if (!json || json.code !== '00000' || typeof json.data !== 'object' || json.data === null) return null;
  return json.data;
}
export function parseSerealChapters(json) {
  const data = body(json);
  const records = data && Array.isArray(data.records) ? data.records.slice(0, MAX_RECORDS) : null;
  if (!records) return {error:'provider_empty_or_changed'};
  const episodes = [];
  for (const r of records) {
    if (!r || typeof r !== 'object') continue;
    // Chapter ids exceed 2^53; only their string form keeps full precision.
    const id = typeof r.id === 'string' ? r.id : null;
    const number = r.sequenceNo;
    if (!/^[0-9]{9,21}$/.test(id) || !Number.isSafeInteger(number) || number < 1 || number > 10000) continue;
    // feeType: 0 free / 1 paid; lockStatus: 1 unlocked / 2 locked. Either flag
    // marking the chapter paid is respected; conflicting flags stay unknown.
    const feePaid = r.feeType === 1, feeFree = r.feeType === 0;
    const statusPaid = r.lockStatus === 2, statusFree = r.lockStatus === 1;
    let locked;
    if (feePaid || statusPaid) locked = true;
    else if (feeFree || statusFree) locked = false;
    episodes.push({originalId:id, number, locked});
  }
  if (!episodes.length) return {error:'provider_empty_or_changed'};
  episodes.sort((a, b) => a.number - b.number);
  return {episodes};
}
export function parseSerealChapterDetail(json, expected) {
  if (!expected || typeof expected.chapterId !== 'string' || !/^[0-9]{9,21}$/.test(expected.chapterId)) return {error:'invalid_episode'};
  const data = body(json);
  if (!data) return {error:'provider_empty_or_changed'};
  const id = typeof data.id === 'string' ? data.id : String(data.id ?? '');
  if (id !== expected.chapterId || data.sequenceNo !== expected.number) return {error:'provider_identity_mismatch'};
  const feePaid = data.feeType === 1, feeFree = data.feeType === 0;
  const statusPaid = data.lockStatus === 2, statusFree = data.lockStatus === 1;
  let access;
  if (feePaid || statusPaid) access = 'paid';
  else if (feeFree || statusFree) access = 'free';
  else access = 'unknown';
  const result = {access};
  if (Number.isSafeInteger(data.videoDuration) && data.videoDuration > 0 && data.videoDuration < 36000) result.duration = data.videoDuration;
  const raw = typeof data.playUrl === 'string' ? data.playUrl : null;
  if (raw) {
    try {
      const u = new URL(raw);
      if (u.protocol === 'https:' && u.hostname === 'new-media-video-sg.serealplus.com' && !u.username && !u.password && !u.port && u.pathname.toLowerCase().endsWith('.mp4')) {
        result.url = u.href; result.format = 'mp4';
      }
    } catch {}
  }
  return result;
}
function cleanTitle(name) {
  return typeof name === 'string' ? name.replace(/\s+/g, ' ').trim().slice(0, 240) : null;
}
export function parseSerealDetail(series, chaptersJson) {
  const data = body(series);
  if (!data) return {error:'provider_empty_or_changed'};
  const id = typeof data.id === 'string' ? data.id : String(data.id ?? '');
  if (!/^[0-9]{9,21}$/.test(id)) return {error:'provider_empty_or_changed'};
  const title = cleanTitle(data.contentName);
  if (!title) return {error:'provider_empty_or_changed'};
  const list = parseSerealChapters(chaptersJson);
  if (list.error) return list;
  const result = {provider:'sereal', originalId:id, title, episodes:list.episodes};
  if (typeof data.introduce === 'string' && data.introduce.trim()) result.synopsis = data.introduce.replace(/\s+/g, ' ').trim().slice(0, 2000);
  if (typeof data.contentCoverUrl === 'string') {
    try { const u = new URL(data.contentCoverUrl); if (u.protocol === 'https:' && u.hostname === 'static.serealshort.com' && !u.username && !u.password && !u.port) result.coverUrl = u.href; } catch {}
  }
  return result;
}
export async function getSerealDetail(path, fetcher=fetch) {
  const id = validContentId(path); if (!id) return {error:'invalid_path'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const series = await apiFetch('/content/video/detail', {contentId:id}, fetcher, controller.signal);
    if (series.error) return series;
    const chapters = await apiFetch('/content/video/chapter/list', {contentId:id, pageIndex:'1', pageSize:'999'}, fetcher, controller.signal);
    if (chapters.error) return chapters;
    return parseSerealDetail(series.json, chapters.json);
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
export async function getSerealPlayback(path, number, fetcher=fetch) {
  const id = validContentId(path);
  if (!id) return {error:'invalid_path'};
  if (!Number.isSafeInteger(number) || number < 1 || number > 10000) return {error:'invalid_episode'};
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 10000);
  try {
    const chapters = await apiFetch('/content/video/chapter/list', {contentId:id, pageIndex:'1', pageSize:'999'}, fetcher, controller.signal);
    if (chapters.error) return chapters;
    const list = parseSerealChapters(chapters.json);
    if (list.error) return list;
    const episode = list.episodes.find(e => e.number === number);
    if (!episode) return {error:'episode_not_found'};
    if (episode.locked === true) return {error:'source_locked'};
    if (episode.locked !== false) return {error:'access_unknown'};
    const chapter = await apiFetch('/content/video/chapter/detail', {contentId:id, chapterId:episode.originalId}, fetcher, controller.signal);
    if (chapter.error) return chapter;
    const media = parseSerealChapterDetail(chapter.json, {chapterId:episode.originalId, number});
    if (!media || media.error === 'provider_identity_mismatch' || media.error === 'invalid_episode') return {error:'provider_empty_or_changed'};
    if (media.error) return media;
    // The chapter detail restates its own fee state; a playUrl on a paid chapter
    // is never treated as entitlement.
    if (media.access === 'paid') return {error:'source_locked'};
    if (media.access !== 'free') return {error:'access_unknown'};
    if (!media.url || media.format !== 'mp4') return {error:'video_unavailable'};
    return {provider:'sereal', originalId:id, episodeId:episode.originalId, number, url:media.url, format:'mp4', ...(media.duration ? {duration:media.duration} : {})};
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
