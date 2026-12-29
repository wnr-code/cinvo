// Public homepage metadata only. Not a stream extractor and not a playback proxy.
// Never accept an upstream URL from clients.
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
// Handler collects text from each anchor in document order, including nested text nodes.
export function createAnchorHandler() {
  const items = new Map(); let current = null;
  return {
    items,
    element(element) {
      const href = element.getAttribute('href') || '';
      const match = /^\/episode\/[a-z0-9-]+-([0-9]+)\/?$/i.exec(href);
      if (!match) return;
      const candidate = {id:match[1], href, text:''};
      current = candidate;
      element.onEndTag(() => {
        const title = decodeEntities(candidate.text).replace(/\s+/g,' ').trim();
        if (title && title.length <= 240 && !items.has(candidate.id)) {
          items.set(candidate.id, {provider:'netshort',originalId:candidate.id,title,sourceUrl:ORIGIN+candidate.href});
        }
        if (current === candidate) current = null;
      });
    },
    text(chunk) { if (current && current.text.length <= 1024) current.text += chunk.text; }
  };
}
export async function getNetshortCatalog(fetcher = fetch, Rewriter = globalThis.HTMLRewriter) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 10000);
  let phase = 'fetch';
  try {
    let next = ORIGIN + '/';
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
    // Bound the incoming stream before handing it to HTMLRewriter.
    if (!upstream.body || !Rewriter) return {error:'provider_unavailable'};
    phase = 'read';
    const reader = upstream.body.getReader(); const chunks = []; let size = 0;
    for (;;) { const {done,value} = await reader.read(); if (done) break; size += value.byteLength; if (size > MAX_HTML_BYTES) { await reader.cancel(); return {error:'provider_response_too_large'}; } chunks.push(value); }
    const bytes = new Uint8Array(size); let offset=0; for (const part of chunks) {bytes.set(part,offset);offset+=part.byteLength;}
    phase = 'parse';
    const handler = createAnchorHandler();
    const rewritten = new Rewriter().on('a[href]', handler).transform(new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));
    await rewritten.arrayBuffer();
    const items = Array.from(handler.items.values());
    return items.length ? {provider:'netshort',items} : {error:'provider_empty_or_changed'};
  } catch (error) { const message = String(error?.message || '').toLowerCase(); const kind = error?.name === 'AbortError' ? 'timeout' : message.includes('redirect') ? 'redirect_error' : message.includes('fetch') ? 'fetch_error' : 'upstream_failure'; return {error:'provider_unavailable', phase, kind}; }
  finally { clearTimeout(timeout); }
}
