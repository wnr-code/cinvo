import {netshortMetadata} from "./source-cover-metadata.mjs";


const ORIGIN = 'https://netshort.com';
const MAX_HTML_BYTES = 2_000_000;
export function decodeEntities(text) {
  const named = {amp:'&',lt:'<',gt:'>',quot:'"',apos:"'",nbsp:' '};
  return text.replace(/&(#x[0-9a-f]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);/gi, (original, entity) => {
    if (entity[0] !== '#') return named[entity.toLowerCase()] ?? original;
    const hex = entity[1]?.toLowerCase() === 'x';
    const value = Number.parseInt(entity.slice(hex ? 2 : 1), hex ? 16 : 10);
    return Number.isInteger(value) && value > 0 && value <= 0x10ffff && !(value >= 0xd800 && value <= 0xdfff) ? String.fromCodePoint(value) : original;
  });
}

export function createAnchorHandler(language='en') {
  const items = new Map(); let current = null;
  return {
    items,
    element(element) {
      const href = element.getAttribute('href') || '';
      const match = /^\/(id\/)?episode\/[a-z0-9-]+-([0-9]+)\/?$/i.exec(href);
      if (match && ((language==='id') !== !!match[1])) return;
      if (!match) return;
      const candidate = {id:match[2], href, text:'', coverUrl:null, alt:''};
      current = candidate;
      element.onEndTag(() => {
        const title = decodeEntities(candidate.alt || candidate.text).replace(/\s+/g,' ').trim();
        const existing = items.get(candidate.id);
        if (title && title.length <= 240 && !existing) {
          items.set(candidate.id, {provider:'netshort',originalId:candidate.id,title,sourceUrl:ORIGIN+candidate.href,...(candidate.coverUrl ? {coverUrl:candidate.coverUrl} : {})});
        } else if (existing && candidate.coverUrl && !existing.coverUrl) existing.coverUrl = candidate.coverUrl;
        if (current === candidate) current = null;
      });
    },
    text(chunk) { if (current && current.text.length <= 1024) current.text += chunk.text; },
    image(element) {
      if (!current) return;
      const src = element.getAttribute('src') || '';
      try { const url = new URL(src); if (url.protocol === 'https:' && url.hostname === 'awscover.netshort.com' && !url.username && !url.password) current.coverUrl = url.href; } catch {}
      current.alt = element.getAttribute('alt') || '';
    }
  };
}
export async function getNetshortCatalog(fetcher = fetch, Rewriter = globalThis.HTMLRewriter, language='en') {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 10000);
  let phase = 'fetch';
  try {
    let next = ORIGIN + (language==='id'?'/id/':'/');
    let upstream;
    for (let redirects = 0; redirects <= 3; redirects++) {
      upstream = await fetcher(next, {headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
      if (![301,302,303,307,308].includes(upstream.status)) break;
      if (redirects === 3) return {error:'provider_redirect_limit'};
      const location = upstream.headers.get('location');
      if (!location) return {error:'provider_redirect_invalid'};
      const target = new URL(location, next);
      if (target.origin !== ORIGIN) return {error:'provider_redirect_external'};
      next = target.href;
    }
    if (!upstream.ok) return {error:'provider_unavailable', upstreamStatus:upstream.status};
    const len = Number(upstream.headers.get('content-length') || 0);
    if (len > MAX_HTML_BYTES) return {error:'provider_response_too_large'};

    if (!upstream.body || !Rewriter) return {error:'provider_unavailable'};
    phase = 'read';
    const reader = upstream.body.getReader(); const chunks = []; let size = 0;
    for (;;) { const {done,value} = await reader.read(); if (done) break; size += value.byteLength; if (size > MAX_HTML_BYTES) { await reader.cancel(); return {error:'provider_response_too_large'}; } chunks.push(value); }
    const bytes = new Uint8Array(size); let offset=0; for (const part of chunks) {bytes.set(part,offset);offset+=part.byteLength;}
    phase = 'parse';
    const handler = createAnchorHandler(language),scripts=[];let script='';
    const scriptHandler={element(element){script='';element.onEndTag(()=>{if(script.length<=500000)scripts.push(script)})},text(chunk){if(script.length<=500000)script+=chunk.text}};
    const rewritten = new Rewriter().on('a[href]', handler).on('a[href] img', {element: element => handler.image(element)}).on('script',scriptHandler).transform(new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));
    await rewritten.arrayBuffer();
    const metadata=netshortMetadata(scripts,language);
    const items = Array.from(handler.items.values());
    for(const item of items) {const row=metadata.get(item.originalId);if(row){item.title=row.title;item.coverUrl=row.cover}}
    return items.length ? {provider:'netshort',items} : {error:'provider_empty_or_changed'};
  } catch (error) { const message = String(error?.message || '').toLowerCase(); const kind = error?.name === 'AbortError' ? 'timeout' : message.includes('redirect') ? 'redirect_error' : message.includes('fetch') ? 'fetch_error' : 'upstream_failure'; return {error:'provider_unavailable', phase, kind}; }
  finally { clearTimeout(timeout); }
}
