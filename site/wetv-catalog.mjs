const ORIGIN = 'https://wetv.vip';
const MAX_HTML_BYTES = 2_000_000;
const MAX_ITEMS = 500;
const VERIFIED_SNAPSHOT = Object.freeze([
  Object.freeze({provider:'wetv',originalId:'870uyol5lt02ide',title:'Cinta terlarang siluman rubah',sourceUrl:'https://wetv.vip/id/play/870uyol5lt02ide',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/39/cover/cover_hz_1491988.jpg'}),
  Object.freeze({provider:'wetv',originalId:'aotlc30cpo6hbkw',title:'Terlahir Kembali Jadi Bintang di Istana Selir',sourceUrl:'https://wetv.vip/id/play/aotlc30cpo6hbkw',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/77/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:'b8y91cf93lj2u0q',title:'Malam Ini, Tidur Nyenyak karena Ada Kamu',sourceUrl:'https://wetv.vip/id/play/b8y91cf93lj2u0q',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/76/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:'r8s0kuzi1zzulwi',title:'Lukisan Bermata, Penghubung Dua Alam',sourceUrl:'https://wetv.vip/id/play/r8s0kuzi1zzulwi',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/75/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:"vtj6oydkwttx1pa",title:"He Divorced the Wrong Dragon Princess",sourceUrl:"https://wetv.vip/id/play/vtj6oydkwttx1pa",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vtj6oydkwttx1pa1798015930476/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"54g83eqg0at2i31",title:"Handed My Sister the Crown, Married the True Prince",sourceUrl:"https://wetv.vip/id/play/54g83eqg0at2i31",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/54g83eqg0at2i311797825528725/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"0hh3wjai17pl61p",title:"The Forbidden Wife",sourceUrl:"https://wetv.vip/id/play/0hh3wjai17pl61p",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/0hh3wjai17pl61p1798507154480/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"mela7x5p6zp0jig",title:"My Pie-Seller Fiancé Is the Hidden King",sourceUrl:"https://wetv.vip/id/play/mela7x5p6zp0jig",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/mela7x5p6zp0jig1798024906056/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"7743sd3e3p9s3qr",title:"Yang Bijak Tak Jatuh Cinta, Sang Selir Ogah Tanggung Jawab",sourceUrl:"https://wetv.vip/id/play/7743sd3e3p9s3qr",coverUrl:"https://puui.wetvinfo.com/wetv/cms/opspic/tasks/78/cover/cover_vt_1491988_large.jpg"}),
  Object.freeze({provider:'wetv',originalId:"pwtt4eua3ebrzwc",title:"My Golden Lords, It's Too Late",sourceUrl:"https://wetv.vip/id/play/pwtt4eua3ebrzwc",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/pwtt4eua3ebrzwc1798024501173/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"nblb2xzybxeayij",title:"The Sleeping Marshal's Bride",sourceUrl:"https://wetv.vip/id/play/nblb2xzybxeayij",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/nblb2xzybxeayij1798014981624/0?imageMogr2/thumbnail/800x"})
]);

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

function episodeDurationSeconds(value) {
  if (typeof value !== 'string') return null;
  const parts = /^PT(?:(\d{1,3})H)?(?:(\d{1,2})M)?(?:(\d{1,2})S)?$/.exec(value);
  if (!parts || !parts.slice(1).some(Boolean)) return null;
  const seconds = Number(parts[1] || 0) * 3600 + Number(parts[2] || 0) * 60 + Number(parts[3] || 0);
  return seconds > 0 ? seconds : null;
}

function verifiedShortMetadata(documents, id) {
  for (const document of documents) {
    const graph = Array.isArray(document?.['@graph']) ? document['@graph'] : [document];
    const series = graph.find(item => item?.['@type'] === 'TVSeries');
    const episode = graph.find(item => item?.['@type'] === 'TVEpisode');
    const video = graph.find(item => item?.['@type'] === 'VideoObject');
    if (!series || !episode || !video || episode.episodeNumber !== 1 || !Number.isSafeInteger(series.numberOfEpisodes) || series.numberOfEpisodes < 2) continue;
    const seriesPath = (() => { try { const u = new URL(series.url); return u.origin === ORIGIN ? safePath(u.pathname, 'detail') : null; } catch { return null; } })();
    const seriesId = seriesPath && /\/(?:fullplay|play)\/([a-z0-9]{8,40})/i.exec(seriesPath)?.[1];
    if (seriesId !== id || episode.partOfSeries?.['@id'] !== series['@id'] || episode.video?.['@id'] !== video['@id']) continue;
    if (episode.url !== video.url) continue;
    try {
      const episodeUrl = new URL(episode.url);
      if (episodeUrl.origin !== ORIGIN || !new RegExp('^/(?:id/|en/)?(?:fullplay|play)/' + id + '/[a-z0-9]{8,40}(?:-[^/]+)?/?$', 'i').test(episodeUrl.pathname)) continue;
    } catch { continue; }
    const seconds = episodeDurationSeconds(video.duration);
    const title = cleanText(series.name);
    if (seconds && seconds <= 300 && title && title.length <= 240) return {title, seconds};
  }
  return null;
}

async function verifyShortCandidate(candidate, fetcher, Rewriter) {
  const fetched = await fetchOfficial(candidate.path, fetcher);
  if (fetched.error) return null;
  let script = '';
  const documents = [];
  const handler = {
    element(element) {
      script = '';
      element.onEndTag(() => {
        if (script.length <= 200000) { try { documents.push(JSON.parse(script)); } catch {} }
        script = '';
      });
    },
    text(chunk) { if (script.length <= 200000) script += chunk.text; }
  };
  try {
    await new Rewriter().on('script[type="application/ld+json"]',handler).transform(fetched.html).arrayBuffer();
    const verified = verifiedShortMetadata(documents, candidate.id);
    if (!verified) return null;
    return {provider:'wetv',originalId:candidate.id,title:verified.title,sourceUrl:ORIGIN+candidate.path,...(candidate.coverUrl ? {coverUrl:candidate.coverUrl} : {})};
  } catch { return null; }
}

export async function getWeTVCatalog(fetcher = fetch, Rewriter = globalThis.HTMLRewriter, language = 'id', snapshot = VERIFIED_SNAPSHOT) {
  const fallback = () => snapshot.length ? {provider:'wetv',items:snapshot.map(item=>({...item,sourceUrl:language==='en'?item.sourceUrl.replace('/id/play/','/en/play/'):item.sourceUrl})),catalogSource:'snapshot'} : {provider:'wetv',error:'provider_empty_or_changed'};
  if (!Rewriter) return fallback();
  const path = language === 'en' ? '/en/channel/10336?id=10336' : '/id/channel/10336?id=10336';
  const fetched = await fetchOfficial(path, fetcher);
  if (fetched.error) return fallback();
  const candidates = new Map();
  let current = null;
  const handler = {
    element(element) {
      const href = element.getAttribute('href') || '';
      const match = /^\/(?:id\/|en\/)?(?:fullplay|play)\/([a-z0-9]{8,40})(?:-([^/?#]+))?\/?$/i.exec(href);
      if (!match) return;
      const candidate = {id:match[1],path:href,title:'',coverUrl:null};
      current = candidate;
      element.onEndTag(() => {
        if (!candidates.has(candidate.id) && candidates.size < 20) candidates.set(candidate.id,candidate);
        else if (candidates.has(candidate.id) && !candidates.get(candidate.id).coverUrl && candidate.coverUrl) candidates.get(candidate.id).coverUrl = candidate.coverUrl;
        if (current === candidate) current = null;
      });
    },
    image(element) {
      if (!current) return;
      const src = element.getAttribute('src') || element.getAttribute('data-src') || '';
      try {
        const image = new URL(src, ORIGIN);
        if (image.protocol === 'https:' && ['wetv.vip','puui.wetvinfo.com','puui.qpic.cn','vcover-vt-pic.wetvinfo.com'].includes(image.hostname) && !image.username && !image.password && !image.port) current.coverUrl = image.href;
      } catch {}
    }
  };
  let channelVerified = false;
  let inlineScript = '';
  const scripts = {
    element(element) {
      inlineScript = '';
      element.onEndTag(() => {
        const match = /^self\.__next_f\.push\((.*)\)\s*;?$/s.exec(inlineScript.trim());
        if (!match) return;
        try {
          const payload = JSON.parse(match[1]);
          const body = Array.isArray(payload) && typeof payload[1] === 'string' ? payload[1].replace(/^[0-9a-f]+:/i,'') : '';
          const parsed = JSON.parse(body);
          if (Array.isArray(parsed) && parsed[3]?.data?.channelId === '10336') channelVerified = true;
        } catch {}
      });
    },
    text(chunk) { if (inlineScript.length <= 500000) inlineScript += chunk.text; }
  };
  const transformed = new Rewriter().on('a[href]',handler).on('a[href] img',{element:element=>handler.image(element)}).on('script',scripts).transform(fetched.html);
  await transformed.arrayBuffer();
  if (!channelVerified) return fallback();
  const verified = await Promise.all([...candidates.values()].map(item => verifyShortCandidate(item, fetcher, Rewriter)));
  const items = verified.filter(Boolean);
  if (!items.length) return fallback();
  const seen = new Set(items.map(item=>item.originalId));
  for (const item of fallback().items || []) if (!seen.has(item.originalId)) items.push(item);
  return {provider:'wetv',items,catalogSource:'live'};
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
  let inlineScript = '';
  const scripts = {
    element(element) {
      inlineScript = '';
      element.onEndTag(() => {
        const match = /^self\.__next_f\.push\((\[[\s\S]*\])\)\s*;?$/.exec(inlineScript.trim());
        if (!match) return;
        try {
          const envelope = JSON.parse(match[1]);
          if (!Array.isArray(envelope) || typeof envelope[1] !== 'string' || envelope[1].length > 500000) return;
          const payload = envelope[1].replace(/^[a-f0-9]+:/i,'');
          const parsed = JSON.parse(payload);
          const state = Array.isArray(parsed) ? parsed[3] : null;
          if (!state || state.cid !== seriesId || !Array.isArray(state.episodes)) return;
          const prefix = path.startsWith('/en/') ? '/en' : path.startsWith('/id/') ? '/id' : '';
          const seenNumbers = new Set([...episodes.values()].map(episode=>episode.number));
          for (const entry of state.episodes.slice(0,MAX_ITEMS)) {
            const id = typeof entry?.id === 'string' ? entry.id : '';
            const rawNumber = String(entry?.episode ?? '');
            const number = /^[0-9]{1,4}$/.test(rawNumber) ? Number(rawNumber) : 0;
            if (!/^[a-z0-9]{8,40}$/i.test(id) || number < 1 || seenNumbers.has(number) || episodes.has(id) || /trailer/i.test(String(entry.title || ''))) continue;
            seenNumbers.add(number);
            episodes.set(id,{originalId:id,number,title:cleanText(entry.title) || 'Episode ' + number,locked:null,url:ORIGIN+prefix+'/play/'+seriesId+'/'+id});
          }
          const album = state.album;
          const rawIds = album?.video_ids_country;
          const ids = typeof rawIds === 'string' ? rawIds.split(/[+,]/).map(id=>id.trim()) : Array.isArray(rawIds) ? rawIds.map(id=>String(id).trim()) : [];
          const count = Number(album?.episode_updated_country);
          const known = [...episodes.values()];
          const reliable = album?.id === seriesId && Number.isSafeInteger(count) && count >= 2 && count <= MAX_ITEMS && ids.length === count && ids.every(id=>/^[a-z0-9]{11}$/i.test(id)) && new Set(ids).size === ids.length && known.length >= 2 && known.every(entry=>ids[entry.number-1] === entry.originalId);
          if (reliable) ids.forEach((id,index)=>{
            const number=index+1;
            if (!episodes.has(id) && episodes.size < MAX_ITEMS) episodes.set(id,{originalId:id,number,title:'Episode '+number,locked:null,url:ORIGIN+prefix+'/play/'+seriesId+'/'+id});
          });
        } catch {}
      });
    },
    text(chunk) { if (inlineScript.length <= 500000) inlineScript += chunk.text; }
  };
  const transformed = new Rewriter().on('meta[property],meta[name]',meta).on('a[href]',anchors).on('script',scripts).transform(fetched.html);
  await transformed.arrayBuffer();
  const list = [...episodes.values()].sort((a,b)=>a.number-b.number);
  return list.length ? {provider:'wetv',originalId:seriesId,title,synopsis,episodes:list,playbackMode:'official_webview'} : {provider:'wetv',originalId:seriesId,title,synopsis,error:'provider_empty_or_changed'};
}
