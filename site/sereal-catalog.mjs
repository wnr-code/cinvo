// Sereal+ catalog from the public content/video/list endpoint. The API caps
// page size at 20 records, so a small fixed number of pages is collected per
// call. English only — the source has no Indonesian catalog.
const API = 'https://web-api.serealplus.com';
const PAGES = 3;          // 60 titles per call
const PAGE_SIZE = 20;     // API cap
const MAX_BODY = 2_000_000;

function clean(text, limit) {
  return typeof text === 'string' ? text.replace(/\s+/g, ' ').trim().slice(0, limit) : null;
}
export function parseSerealList(pages) {
  if (!Array.isArray(pages) || !pages.length) return {error:'provider_empty_or_changed'};
  const items = new Map();
  for (const page of pages) {
    const json = page;
    if (!json || json.code !== '00000' || typeof json.data !== 'object' || json.data === null || !Array.isArray(json.data.records)) continue;
    for (const r of json.data.records) {
      if (!r || typeof r !== 'object') continue;
      const id = typeof r.id === 'string' ? r.id : null;
      const title = clean(r.contentName, 240);
      if (!id || !/^[0-9]{9,21}$/.test(id) || !title || items.has(id)) continue;
      const item = {provider:'sereal', originalId:id, title, sourceUrl:'https://www.sereal.com/reel-shorts/' + id + '/1/'};
      if (typeof r.contentCoverUrl === 'string') {
        try { const u = new URL(r.contentCoverUrl); if (u.protocol === 'https:' && u.hostname === 'static.serealshort.com' && !u.username && !u.password && !u.port) item.coverUrl = u.href; } catch {}
      }
      if (Number.isSafeInteger(r.chapterNum) && r.chapterNum > 0 && r.chapterNum <= 10000) item.episodeCount = r.chapterNum;
      items.set(id, item);
    }
  }
  if (!items.size) return {error:'provider_empty_or_changed'};
  return {provider:'sereal', language:'en', items:[...items.values()].slice(0, 120)};
}
export async function getSerealCatalog(fetcher=fetch) {
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 15000);
  try {
    const pages = [];
    for (let pageIndex = 1; pageIndex <= PAGES; pageIndex++) {
      const url = API + '/content/video/list?pageIndex=' + pageIndex + '&pageSize=' + PAGE_SIZE;
      const r = await fetcher(url, {headers:{Accept:'application/json'}, redirect:'manual', signal: controller.signal});
      if (!r.ok || !r.body) return {error:'provider_unavailable'};
      if (Number(r.headers.get('content-length') || 0) > MAX_BODY) return {error:'provider_response_too_large'};
      const text = await r.text();
      if (text.length > MAX_BODY) return {error:'provider_response_too_large'};
      let json;
      try { json = JSON.parse(text); } catch { return {error:'provider_empty_or_changed'}; }
      pages.push(json);
      // The API reports hasMore:false regardless of the 1447-record total; page
      // count is the only reliable stop condition.
      const data = json && json.data;
      if (!data || !Array.isArray(data.records) || data.records.length < PAGE_SIZE) break;
    }
    return parseSerealList(pages);
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
