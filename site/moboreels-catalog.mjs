// Public MoboReels homepage metadata only. Not a stream extractor and not a
// playback proxy. Titles and covers come from the homepage anchors; the link
// path is the source of identity.
const ORIGIN = 'https://www.moboreels.com';

export function createAnchorHandler(language='en') {
  const items = new Map(); let current = null;
  return {
    items,
    element(element) {
      const href = element.getAttribute('href') || '';
      const match = /^\/(id\/)?drama\/[a-z0-9%-]{1,150}?([0-9]{6,21})\/?$/i.exec(href);
      if (!match) return;
      // Language comes from which homepage was fetched — the /id/ homepage links
      // its Indonesian catalog through canonical /drama/ paths.
      const candidate = {id:match[2], href, text:'', coverUrl:null, alt:''};
      current = candidate;
      element.onEndTag(() => {
        const title = (candidate.text.trim() || candidate.alt).replace(/\s+/g,' ').trim();
        const existing = items.get(candidate.id);
        if (title && title.length <= 240 && !existing) items.set(candidate.id, {provider:'moboreels', originalId:candidate.id, title, sourceUrl:ORIGIN+candidate.href, ...(candidate.coverUrl ? {coverUrl:candidate.coverUrl} : {})});
        else if (existing && candidate.coverUrl && !existing.coverUrl) existing.coverUrl = candidate.coverUrl;
        if (current === candidate) current = null;
      });
    },
    text(chunk) { if (current && current.text.length <= 1024) current.text += chunk.text; },
    image(element) {
      if (!current) return;
      const src = element.getAttribute('src') || '';
      try { const url = new URL(src); if (url.protocol === 'https:' && url.hostname === 'video-cdn3.cdreader.com' && !url.username && !url.password && !url.port) current.coverUrl = url.origin + url.pathname; } catch {}
      current.alt = element.getAttribute('alt') || '';
    },
  };
}
export async function getMoboreelsCatalog(fetcher=fetch, Rewriter=globalThis.HTMLRewriter, language='en') {
  const target = ORIGIN + (language === 'id' ? '/id/' : '/');
  try {
    const response = await fetcher(target, {headers:{Accept:'text/html'}, redirect:'manual'});
    if (response.status >= 300 && response.status < 400) return {error:'provider_redirect_external'};
    if (!response.ok || !response.body) return {error:'provider_unavailable'};
    const handler = createAnchorHandler(language);
    await new Rewriter().on('a', handler).on('a img', {element: handler.image}).transform(response).arrayBuffer();
    if (!handler.items.size) return {error:'provider_empty_or_changed'};
    return {provider:'moboreels', language, items:[...handler.items.values()].slice(0, 120)};
  } catch { return {error:'provider_unavailable'}; }
}
