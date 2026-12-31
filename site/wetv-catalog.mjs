const ORIGIN = 'https://wetv.vip';
const MAX_HTML_BYTES = 2_000_000;
const MAX_ITEMS = 500;

function safePath(value, kind) {
  if (typeof value !== 'string' || value.length > 500 || !value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return null;
  let url;
  try { url = new URL(value, ORIGIN); } catch { return null; }
  if (url.origin !== ORIGIN || url.username || url.password || url.hash) return null;
  const path = url.pathname;
  if (kind === 'catalog' && !/^\/(?:id\/)?$/.test(path)) return null;
  if (kind === 'detail' && !/^\/(?:id\/|en\/)?(?:fullplay|play)\/[a-z0-9]{8,40}(?:-[^/]{1,160})?\/?$/i.test(path)) return null;
  return path;
}

function cleanText(value, limit = 240) {
  return String(value || '').replace(/\s+/g, ' ').trim().slice(0, limit);
}

function slugTitle(path) {
  const slug = path.split('/').filter(Boolean).at(-1) || '';
  const value = slug.replace(/^[a-z0-9]{8,40}-/i, '').replace(/[_-]+/g, ' ');
  try { return cleanText(decodeURIComponent(value)); } catch { return cleanText(value); }
}

async function fetchOfficial(path, fetcher) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 10000);
  try {
    let next = ORIGIN + path;
    let response;
    for (let hop = 0; hop <= 3; hop++) {
      response = await fetcher(next, {headers:{Accept:'text/html,application/xhtml+xml', 'Accept-Language':'id,en;q=0.8'},redirect:'manual',signal:controller.signal});
      if (![301,302,303,307,308].includes(response.status)) break;
      if (hop === 3) return {error:'provider_redirect_limit'};
      const location = response.headers.get('location');
      if (!location) return {error:'provider_redirect_invalid'};
      const target = new URL(location, next);
      if (target.origin !== ORIGIN || target.username || target.password) return {error:'provider_redirect_external'};
      next = target.href;
    }
    if (!response?.ok) return {error:'provider_unavailable',upstreamStatus:response?.status || 0};
    if (!response.body) return {error:'provider_unavailable'};
    const declared = Number(response.headers.get('content-length') || 0);
    if (declared > MAX_HTML_BYTES) return {error:'provider_response_too_large'};
    const reader = response.body.getReader();
    const chunks = []; let size = 0;
    for (;;) {
      const {done,value} = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > MAX_HTML_BYTES) { await reader.cancel(); return {error:'provider_response_too_large'}; }
      chunks.push(value);
    }
    const bytes = new Uint8Array(size); let offset = 0;
    for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
    return {html:new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}})};
  } catch (error) {
    return {error:error?.name === 'AbortError' ? 'provider_timeout' : 'provider_unavailable'};
  } finally { clearTimeout(timer); }
}

export async function getWeTVCatalog(fetcher = fetch, Rewriter = globalThis.HTMLRewriter, language = 'id') {
  if (!Rewriter) return {provider:'wetv',error:'provider_unavailable'};
  const path = language === 'en' ? '/' : '/id/';
  const fetched = await fetchOfficial(path, fetcher);
  if (fetched.error) return {provider:'wetv',...fetched};
  const items = new Map();
  let current = null;
  const handler = {
    element(element) {
      const category = ['data-content-type','data-category','data-genre'].map(name => element.getAttribute(name) || '').join(' ');
      if (!/(?:^|[\s,])(?:short-drama|short_drama|shortdrama|micro-drama)(?:$|[\s,])/i.test(category)) return;
      const href = element.getAttribute('href') || '';
      const match = /^\/(?:id\/|en\/)?(?:fullplay|play)\/([a-z0-9]{8,40})(?:-([^/?#]+))?\/?$/i.exec(href);
      if (!match) return;
      const candidate = {id:match[1],path:href,title:'',coverUrl:null};
      current = candidate;
      element.onEndTag(() => {
        const extracted = cleanText(candidate.title);
        const title = !extracted || /^(tonton|watch|play|lihat)$/i.test(extracted) ? slugTitle(candidate.path) : extracted;
        if (title && title.length <= 240 && !items.has(candidate.id) && items.size < MAX_ITEMS) {
          items.set(candidate.id,{provider:'wetv',originalId:candidate.id,title,sourceUrl:ORIGIN+candidate.path,...(candidate.coverUrl ? {coverUrl:candidate.coverUrl} : {})});
        }
        if (current === candidate) current = null;
      });
    },
    text(chunk) { if (current && current.title.length < 500) current.title += chunk.text; },
    image(element) {
      if (!current) return;
      const src = element.getAttribute('src') || element.getAttribute('data-src') || '';
      try {
        const image = new URL(src, ORIGIN);
        if (image.protocol === 'https:' && ['wetv.vip','puui.wetvinfo.com','puui.qpic.cn'].includes(image.hostname) && !image.username && !image.password) current.coverUrl = image.href;
      } catch {}
    }
  };
  const transformed = new Rewriter().on('a[href]',handler).on('a[href] img',{element:element=>handler.image(element)}).transform(fetched.html);
  await transformed.arrayBuffer();
  const result = [...items.values()];
  return result.length ? {provider:'wetv',items:result} : {provider:'wetv',error:'provider_empty_or_changed'};
}

export async function getWeTVDetail(value, fetcher = fetch, Rewriter = globalThis.HTMLRewriter) {
  const path = safePath(value,'detail');
  if (!path) return {provider:'wetv',error:'invalid_path'};
  if (!Rewriter) return {provider:'wetv',error:'provider_unavailable'};
  const seriesId = /\/(?:fullplay|play)\/([a-z0-9]{8,40})/i.exec(path)?.[1];
  const fetched = await fetchOfficial(path,fetcher);
  if (fetched.error) return {provider:'wetv',...fetched};
  const episodes = new Map();
  let title = slugTitle(path);
  let synopsis = '';
  const meta = {
    element(element) {
      const property = element.getAttribute('property') || element.getAttribute('name') || '';
      if (property === 'og:title' || property === 'twitter:title') title = cleanText(element.getAttribute('content'),240) || title;
      if (property === 'og:description' || property === 'description') synopsis = cleanText(element.getAttribute('content'),4000);
    }
  };
  let currentEpisode = null;
  const anchors = {
    element(element) {
      const href = element.getAttribute('href') || '';
      const match = new RegExp('^/(?:id/|en/)?(?:fullplay|play)/' + seriesId + '/([a-z0-9]{8,40})(?:-([^/?#]+))?/?$','i').exec(href);
      if (!match) return;
      const suffix = match[2] || '';
      if (/trailer/i.test(suffix)) return;
      const numberMatch = /(?:^|[^a-z])ep(?:isode)?[_\s-]*0*(\d{1,4})/i.exec(suffix);
      const candidate = {id:match[1],path:href,text:'',number:numberMatch ? Number(numberMatch[1]) : 0};
      if (!candidate.number) {
        const tail = suffix.match(/(?:^|[_-])0*(\d{1,4})(?:[_-]|$)/);
        if (tail) candidate.number = Number(tail[1]);
      }
      if (!candidate.number) return;
      currentEpisode = candidate;
      element.onEndTag(() => {
        const episodeTitle = cleanText(candidate.text,240) || 'Episode ' + candidate.number;
        if (!episodes.has(candidate.id) && episodes.size < MAX_ITEMS) {
          episodes.set(candidate.id,{originalId:candidate.id,number:candidate.number,title:episodeTitle,locked:null,url:ORIGIN+candidate.path});
        }
        if (currentEpisode === candidate) currentEpisode = null;
      });
    },
    text(chunk) {
      if (currentEpisode && currentEpisode.text.length < 300) currentEpisode.text += chunk.text;
    }
  };
  const transformed = new Rewriter().on('meta[property],meta[name]',meta).on('a[href]',anchors).transform(fetched.html);
  await transformed.arrayBuffer();
  const list = [...episodes.values()].sort((a,b)=>a.number-b.number);
  return list.length ? {provider:'wetv',originalId:seriesId,title,synopsis,episodes:list,playbackMode:'official_webview'} : {provider:'wetv',originalId:seriesId,title,synopsis,error:'provider_empty_or_changed'};
}
