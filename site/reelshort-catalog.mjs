// ReelShort public homepage metadata only. This adapter does not extract playback data.
const ORIGIN = 'https://www.reelshort.com';
const MAX_BYTES = 2_000_000;
const SKIP = new Set(['start_play','video','stream','play_url','token','chapters','episode_list']);
export function parseReelshortHome(raw) {
  if (typeof raw !== 'string' || raw.length > MAX_BYTES) return {error:'provider_response_too_large'};
  let data; try { data = JSON.parse(raw); } catch { return {error:'provider_empty_or_changed'}; }
  const root = data?.props?.pageProps?.fallback?.['/api/ms/hall/webInfo'];
  if (!root || typeof root !== 'object') return {error:'provider_empty_or_changed'};
  const stack = [{value:root,depth:0}], items = new Map(); let visited = 0;
  while (stack.length && visited++ < 30000) {
    const {value,depth} = stack.pop();
    if (!value || typeof value !== 'object' || depth > 20) continue;
    if (Array.isArray(value)) { for (let i=value.length-1;i>=0;i--) stack.push({value:value[i],depth:depth+1}); continue; }
    const id = value.book_id, title = value.book_title || value.book_name;
    if (typeof id === 'string' && /^[0-9a-f]{24}$/i.test(id) && typeof title === 'string' && title.trim() && title.length <= 240) {
      let coverUrl; try { const u = new URL(value.book_pic); if (u.protocol === 'https:' && u.hostname === 'v-img.crazymaplestudios.com' && !u.username && !u.password) coverUrl = u.href; } catch {}
      const candidate = {provider:'reelshort',originalId:id,title:title.trim(),...(coverUrl ? {coverUrl} : {}),...(Number.isSafeInteger(value.chapter_count) && value.chapter_count>0 && value.chapter_count<=10000 ? {episodeCount:value.chapter_count} : {})};
      const existing = items.get(id);
      if (!existing) items.set(id,candidate);
      else { if (!existing.coverUrl && coverUrl) existing.coverUrl=coverUrl; if (!existing.episodeCount && candidate.episodeCount) existing.episodeCount=candidate.episodeCount; }
    }
    for (const [key,child] of Object.entries(value)) if (!SKIP.has(key) && child && typeof child === 'object') stack.push({value:child,depth:depth+1});
  }
  return items.size ? {provider:'reelshort',items:[...items.values()]} : {error:'provider_empty_or_changed'};
}
// The localized homepages (/ and /id/) each carry their own public shelf data.
export async function getReelshortCatalog(fetcher=fetch, Rewriter=globalThis.HTMLRewriter, language='en') {
  const prefix = language === 'id' ? '/id' : '';
  const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
  try {
    let next=ORIGIN+prefix+'/',response;
    for (let redirects=0;redirects<=3;redirects++) {
      response=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
      if (![301,302,303,307,308].includes(response.status)) break;
      if (redirects===3 || !response.headers.get('location')) return {error:'provider_redirect_invalid'};
      const target=new URL(response.headers.get('location'),next);
      if (target.origin!==ORIGIN || target.username || target.password) return {error:'provider_redirect_external'};
      next=target.href;
    }
    if (!response.ok) return [401,403,429].includes(response.status) ? {error:'source_refused',upstreamStatus:response.status} : {error:'provider_unavailable'};
    if (!response.body || !Rewriter) return {error:'provider_unavailable'};
    if (Number(response.headers.get('content-length')||0)>MAX_BYTES) return {error:'provider_response_too_large'};
    const reader=response.body.getReader(),chunks=[];let size=0;
    for (;;) {const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>MAX_BYTES){await reader.cancel();return {error:'provider_response_too_large'}}chunks.push(value)}
    const bytes=new Uint8Array(size);let offset=0;for(const part of chunks){bytes.set(part,offset);offset+=part.byteLength}
    let json='';
    const handler={text(chunk){if(json.length<=MAX_BYTES)json+=chunk.text}};
    const transformed=new Rewriter().on('script#__NEXT_DATA__',handler).transform(new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));
    await transformed.arrayBuffer();
    const parsed=parseReelshortHome(json);
    if (parsed.error) return parsed;
    // Clients open a title through its source page path; keep the locale segment.
    parsed.items=parsed.items.map(item=>({...item,sourceUrl:ORIGIN+prefix+'/movie/'+item.originalId}));
    return parsed;
  } catch { return {error:'provider_unavailable'}; } finally { clearTimeout(timer); }
}
