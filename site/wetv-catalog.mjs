const ORIGIN = 'https://wetv.vip';
const MAX_HTML_BYTES = 2_000_000;
const MAX_ITEMS = 2000;
const VERIFIED_SNAPSHOT = Object.freeze([
  Object.freeze({provider:'wetv',originalId:'870uyol5lt02ide',title:'Cinta terlarang siluman rubah',sourceUrl:'https://wetv.vip/id/play/870uyol5lt02ide',category:'Mini Series',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/39/cover/cover_hz_1491988.jpg'}),
  Object.freeze({provider:'wetv',originalId:'aotlc30cpo6hbkw',title:'Terlahir Kembali Jadi Bintang di Istana Selir',sourceUrl:'https://wetv.vip/id/play/aotlc30cpo6hbkw',category:'Mini Series',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/77/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:'b8y91cf93lj2u0q',title:'Malam Ini, Tidur Nyenyak karena Ada Kamu',sourceUrl:'https://wetv.vip/id/play/b8y91cf93lj2u0q',category:'Mini Series',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/76/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:'r8s0kuzi1zzulwi',title:'Lukisan Bermata, Penghubung Dua Alam',sourceUrl:'https://wetv.vip/id/play/r8s0kuzi1zzulwi',category:'Mini Series',coverUrl:'https://puui.wetvinfo.com/wetv/cms/opspic/tasks/75/cover/cover_hz_1491988_large.jpg'}),
  Object.freeze({provider:'wetv',originalId:"vtj6oydkwttx1pa",title:"He Divorced the Wrong Dragon Princess",sourceUrl:"https://wetv.vip/id/play/vtj6oydkwttx1pa",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vtj6oydkwttx1pa1798015930476/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"54g83eqg0at2i31",title:"Handed My Sister the Crown, Married the True Prince",sourceUrl:"https://wetv.vip/id/play/54g83eqg0at2i31",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/54g83eqg0at2i311797825528725/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"0hh3wjai17pl61p",title:"The Forbidden Wife",sourceUrl:"https://wetv.vip/id/play/0hh3wjai17pl61p",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/0hh3wjai17pl61p1798507154480/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"mela7x5p6zp0jig",title:"My Pie-Seller Fiancé Is the Hidden King",sourceUrl:"https://wetv.vip/id/play/mela7x5p6zp0jig",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/mela7x5p6zp0jig1798024906056/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"7743sd3e3p9s3qr",title:"Yang Bijak Tak Jatuh Cinta, Sang Selir Ogah Tanggung Jawab",sourceUrl:"https://wetv.vip/id/play/7743sd3e3p9s3qr",category:"Mini Series",coverUrl:"https://puui.wetvinfo.com/wetv/cms/opspic/tasks/78/cover/cover_vt_1491988_large.jpg"}),
  Object.freeze({provider:'wetv',originalId:"pwtt4eua3ebrzwc",title:"My Golden Lords, It's Too Late",sourceUrl:"https://wetv.vip/id/play/pwtt4eua3ebrzwc",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/pwtt4eua3ebrzwc1798024501173/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"nblb2xzybxeayij",title:"The Sleeping Marshal's Bride",sourceUrl:"https://wetv.vip/id/play/nblb2xzybxeayij",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/nblb2xzybxeayij1798014981624/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"nmrrmu3fs9sldn4",title:"Liao Zhai",sourceUrl:"https://wetv.vip/id/play/nmrrmu3fs9sldn4",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/nmrrmu3fs9sldn41797327464039/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"kqbw2nykncmi390",title:"What the Heart Wants",sourceUrl:"https://wetv.vip/id/play/kqbw2nykncmi390",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/kqbw2nykncmi3901798507251479/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"94jt6sxiwsjw5n6",title:"Against The Current",sourceUrl:"https://wetv.vip/id/play/94jt6sxiwsjw5n6",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_1407436270_1796288211720811/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"qjw2nif9f1sfbwb",title:"The Melody of Love",sourceUrl:"https://wetv.vip/id/play/qjw2nif9f1sfbwb",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-2_592726869_1796288228296136/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"lyq6l6wc4nncrky",title:"The Road to Splendor",sourceUrl:"https://wetv.vip/id/play/lyq6l6wc4nncrky",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_1528202808_1796288221644265/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"s2sg099pkvsatka",title:"Desire in Reverie",sourceUrl:"https://wetv.vip/id/play/s2sg099pkvsatka",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/s2sg099pkvsatka1796097150640/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"pzk4qf2zu5td6gr",title:"Fourever You Part 2 (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/pzk4qf2zu5td6gr",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_1825526286_1796288227530368/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"5ntcr8ntlf1ql05",title:"Daughter of a Concubine",sourceUrl:"https://wetv.vip/id/play/5ntcr8ntlf1ql05",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/5ntcr8ntlf1ql051795503143143/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"qkpx9wjrpg8stmu",title:"Us in Wonderland",sourceUrl:"https://wetv.vip/id/play/qkpx9wjrpg8stmu",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/qkpx9wjrpg8stmu1798014651715/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"4w64qxojf3p58dw",title:"Love On Hire (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/4w64qxojf3p58dw",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_214574738_1796288204874037/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"507916a4ee5xp3f",title:"My Boss I Love You (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/507916a4ee5xp3f",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/507916a4ee5xp3f1796608001467/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"z506bchzh793iok",title:"Built in love (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/z506bchzh793iok",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_2011909814_1796288240541480/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"le1lbx64do19qal",title:"Blossoms of Power",sourceUrl:"https://wetv.vip/id/play/le1lbx64do19qal",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/le1lbx64do19qal1783060775293/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"z4ucwnxm3vrddoa",title:"The Chemistry (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/z4ucwnxm3vrddoa",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/z4ucwnxm3vrddoa1793354157502/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"eun194q2fs065xo",title:"Tigers Sniff the Rose",sourceUrl:"https://wetv.vip/id/play/eun194q2fs065xo",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/eun194q2fs065xo1793672140109/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"i6yekmap7cxnuy9",title:"Generation to Generation",sourceUrl:"https://wetv.vip/id/play/i6yekmap7cxnuy9",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_561741223_1796288218894564/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"1ci6pha8sn1tf5h",title:"Fourever You",sourceUrl:"https://wetv.vip/id/play/1ci6pha8sn1tf5h",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_938194208_1796288202507795/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"feag2shxw6mx76l",title:"Perfect 10 Liners",sourceUrl:"https://wetv.vip/id/play/feag2shxw6mx76l",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_1190054004_1796288214137206/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"l8u24vqut3sseql",title:"Khom Khlang (Uncut Ver.)",sourceUrl:"https://wetv.vip/id/play/l8u24vqut3sseql",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-2_850382957_1796288220344679/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"3p20haaqwgcp5zb",title:"Pursuit of Jade",sourceUrl:"https://wetv.vip/id/play/3p20haaqwgcp5zb",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/3p20haaqwgcp5zb1772589211786/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"tn57v4wrc6xihiz",title:"Police In Love",sourceUrl:"https://wetv.vip/id/play/tn57v4wrc6xihiz",category:"Mini Series",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_1127338297_1796288236502929/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"nwo9p9nml6dgm8l",title:"The Prisoner of Beauty",sourceUrl:"https://wetv.vip/id/play/nwo9p9nml6dgm8l",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/vcover_vt_pic2_1f6d55-1_858967046_1796288224092194/0?imageMogr2/thumbnail/800x"}),
  Object.freeze({provider:'wetv',originalId:"8mp0bcgl1uvdeoz",title:"Soldiers of Glory",sourceUrl:"https://wetv.vip/id/play/8mp0bcgl1uvdeoz",category:"Drama",coverUrl:"https://vcover-vt-pic.wetvinfo.com/vcover_vt_pic/0/8mp0bcgl1uvdeoz1798511696034/0?imageMogr2/thumbnail/800x"})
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
  const snapshotItems = fallback().items || [];
  const byId = new Map(snapshotItems.map(item=>[item.originalId,item]));
  for (const item of items) if (byId.has(item.originalId)) item.category = byId.get(item.originalId).category;
  const seen = new Set(items.map(item=>item.originalId));
  for (const item of snapshotItems) if (!seen.has(item.originalId)) items.push(item);
  return {provider:'wetv',items,catalogSource:'live'};
}

function decodeHtmlAttribute(value) {
  return String(value||'').replace(/&(?:amp|quot|apos|lt|gt|#(?:[0-9]+|x[0-9a-f]+));/gi, entity=>{
    const named={'&amp;':'&','&quot;':'"','&apos;':"'",'&lt;':'<','&gt;':'>'};
    const lower=entity.toLowerCase();
    if(Object.hasOwn(named,lower)) return named[lower];
    const number=lower.startsWith('&#x') ? parseInt(lower.slice(3,-1),16) : parseInt(lower.slice(2,-1),10);
    return Number.isInteger(number) && number>0 && number<=0x10ffff && !(number>=0xd800 && number<=0xdfff) ? String.fromCodePoint(number) : entity;
  });
}
const EXPLORE_CHANNELS = Object.freeze({all:['0','Semua','All'],series:['2','Serial','TV Series'],variety:['10','Variety Show','Variety'],movies:['1','Film','Movies'],anime:['3','Anime','Anime'],documentary:['9','Dokumenter','Documentary'],children:['106','Anak','Children']});
const EXPLORE_ACCESS = Object.freeze({all:['0','Semua','All'],vip:['1','VIP','VIP'],free:['2','Gratis','Free']});
export async function getWeTVExplore(channel,access,language='id',fetcher=fetch,Rewriter=globalThis.HTMLRewriter) {
  const selectedChannel=EXPLORE_CHANNELS[channel], selectedAccess=EXPLORE_ACCESS[access];
  if(!Object.hasOwn(EXPLORE_CHANNELS,channel) || !Object.hasOwn(EXPLORE_ACCESS,access) || !['id','en'].includes(language)) return {provider:'wetv',error:'invalid_filter'};
  if(!Rewriter) return {provider:'wetv',error:'provider_unavailable'};
  const path='/'+language+'/explorar?pay_status='+selectedAccess[0]+'&first_category='+selectedChannel[0];
  const fetched=await fetchOfficial(path,fetcher);
  if(fetched.error) return {provider:'wetv',...fetched};
  let current=null,filter=null,channelVerified=false,accessVerified=false;
  const items=new Map();
  const handlers={
    element(element) {
      const href=decodeHtmlAttribute(element.getAttribute('href'));
      const cls=element.getAttribute('class')||'';
      const selected=cls.split(/\s+/).includes('selected') || (cls.includes('font-bold') && cls.includes('text-[#ff4a22]'));
      if(selected && (element.getAttribute('dt-params')||'').includes('mod_id=mod_filter')) {
        try {
          const u=new URL(href,ORIGIN);
          if(u.origin===ORIGIN && u.pathname==='/'+language+'/explorar' && u.searchParams.get('first_category')===selectedChannel[0] && u.searchParams.get('pay_status')===selectedAccess[0]) {
            const value={text:''};filter=value;
            element.onEndTag(()=>{
              const text=cleanText(value.text,100);
              if(text===selectedChannel[language==='id'?1:2]) channelVerified=true;
              if(text===selectedAccess[language==='id'?1:2]) accessVerified=true;
              if(filter===value) filter=null;
            });
          }
        } catch {}
      }
      const match=new RegExp('^/'+language+'/(?:play|fullplay)/([a-z0-9]{8,40})/?$','i').exec(href);
      if(!match || element.getAttribute('dt-eid')!=='poster' || !(element.getAttribute('dt-params')||'').includes('mod_id=roll_poster')) return;
      const item={provider:'wetv',originalId:match[1],title:'',sourceUrl:ORIGIN+href};current=item;
      element.onEndTag(()=>{ if(item.title && !items.has(item.originalId) && items.size<60)items.set(item.originalId,item);if(current===item)current=null; });
    },
    text(chunk) { if(filter && filter.text.length<150) filter.text+=chunk.text; }
  };
  const images={element(element){
    if(!current) return;
    current.title=cleanText(decodeHtmlAttribute(element.getAttribute('alt')),240);
    try {
      const src=new URL(decodeHtmlAttribute(element.getAttribute('src')),ORIGIN);
      if(src.protocol==='https:' && ['wetv.vip','puui.wetvinfo.com','puui.qpic.cn','vcover-vt-pic.wetvinfo.com','vcover-vt-pic.puui.qpic.cn'].includes(src.hostname) && !src.username && !src.password && !src.port) current.coverUrl=src.href;
    } catch {}
  }};
  await new Rewriter().on('a[href]',handlers).on('a[href] img',images).transform(fetched.html).arrayBuffer();
  if(!channelVerified || !accessVerified) return {provider:'wetv',error:'provider_filter_unverified'};
  return {provider:'wetv',channel,access,items:[...items.values()],catalogSource:'explore'};
}

function episodeAccess(entry) {
  const status=entry?.default_pay_status;
  if(status===8 && entry.isFree===true) return 'free';
  if(status===6 && entry.isFree===false) return 'vip';
  if(status===9 && entry.isFree===false) return 'rent';
  return null;
}

async function fetchWeTVEpisodes(seriesId,language,fetcher,known) {
  async function page(number) {
    const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),8000);
    try {
      const params=new URLSearchParams({cid:seriesId,type:'episode',size:'50',page:String(number)});
      const response=await fetcher(ORIGIN+'/api/getVideoInfoListByCid?'+params,{headers:{Accept:'application/json',Cookie:'wetv_lang='+language},redirect:'manual',signal:controller.signal});
      if(!response.ok || response.redirected) return null;
      const text=await response.text();if(text.length>1000000)return null;
      const json=JSON.parse(text),data=json?.data;
      if(json.retCode!==0 || !Array.isArray(data?.data) || data.data.length>50 || data.page!==number || !Number.isSafeInteger(data.total) || data.total<0 || typeof data.hasNext!=='boolean')return null;
      return data;
    } catch {return null;} finally {clearTimeout(timer);}
  }
  const first=await page(1);if(!first)return null;
  const maxPages=Math.ceil(first.total/50);
  if(maxPages<1 || first.hasNext!==(maxPages>1))return null;
  const count=Math.min(maxPages,38),pages=[first];
  for(let start=2;start<=count;start+=6) {
    const batch=await Promise.all(Array.from({length:Math.min(6,count-start+1)},(_,i)=>page(start+i)));
    if(batch.some((item,index)=>!item || item.total!==first.total || item.hasNext!==(start+index<maxPages)))return null;
    pages.push(...batch);
  }
  const entries=[],byNumber=new Map(),seen=new Set();
  for(const entry of pages.flatMap(p=>p.data)) {
    const id=typeof entry?.id==='string'?entry.id:'',number=/^[0-9]{1,4}$/.test(String(entry?.episode??''))?Number(entry.episode):0;
    if(!/^[a-z0-9]{8,40}$/i.test(id) || !number || /trailer|preview/i.test(String(entry.title||'')) || !Array.isArray(entry.cover_list) || !entry.cover_list.includes(seriesId) || seen.has(id) || byNumber.has(number))continue;
    const access=episodeAccess(entry),item={originalId:id,number,title:cleanText(entry.title)||'Episode '+number,locked:null,url:ORIGIN+'/'+language+'/play/'+seriesId+'/'+id,...(access?{access}:{})};
    entries.push(item);seen.add(id);byNumber.set(number,id);
  }
  const aligned=known.filter(entry=>byNumber.get(entry.number)===entry.originalId).length;
  if(aligned<Math.min(2,known.length) || known.some(entry=>byNumber.has(entry.number) && byNumber.get(entry.number)!==entry.originalId))return null;
  return {episodes:entries,complete:count===maxPages};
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
  const flightChunks = [];
  const deferredAlbums = [];
  const scripts = {
    element(element) {
      inlineScript = '';
      element.onEndTag(() => {
        const match = /^self\.__next_f\.push\((\[[\s\S]*\])\)\s*;?$/.exec(inlineScript.trim());
        if (!match) return;
        try {
          const envelope = JSON.parse(match[1]);
          if (!Array.isArray(envelope) || typeof envelope[1] !== 'string' || envelope[1].length > 500000) return;
          flightChunks.push(envelope[1]);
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
            if (!/^[a-z0-9]{8,40}$/i.test(id) || number < 1 || /trailer/i.test(String(entry.title || ''))) continue;
            const access=episodeAccess(entry);
            const existing=episodes.get(id);
            if(existing) { if(existing.number===number && access) existing.access=access; continue; }
            if(seenNumbers.has(number)) continue;
            seenNumbers.add(number);
            episodes.set(id,{originalId:id,number,title:cleanText(entry.title) || 'Episode ' + number,locked:null,url:ORIGIN+prefix+'/play/'+seriesId+'/'+id,...(access ? {access} : {})});
          }
          deferredAlbums.push(state.album);
        } catch {}
      });
    },
    text(chunk) { if (inlineScript.length <= 500000) inlineScript += chunk.text; }
  };
  const transformed = new Rewriter().on('meta[property],meta[name]',meta).on('a[href]',anchors).on('script',scripts).transform(fetched.html);
  await transformed.arrayBuffer();
  const textRefs = new Map();
  for (let i=0;i<flightChunks.length-1;i++) {
    const match=/(?:^|\n)([a-f0-9]+):T([a-f0-9]+),$/i.exec(flightChunks[i]);
    if (!match) continue;
    const length=parseInt(match[2],16);
    const content=flightChunks[i+1];
    if (length>0 && length<=30000 && new TextEncoder().encode(content).length===length && !textRefs.has(match[1])) textRefs.set(match[1],content);
  }
  for (const album of deferredAlbums) {
    const raw = album?.video_ids_country;
    const resolved = typeof raw==='string' && /^\$[a-f0-9]+$/i.test(raw) ? textRefs.get(raw.slice(1)) : raw;
    const ids = typeof resolved === 'string' ? resolved.split(/[+,]/).map(id=>id.trim()) : Array.isArray(resolved) ? resolved.map(id=>String(id).trim()) : [];
    const count = Number(album?.episode_updated_country);
    const known = [...episodes.values()];
    const reliable = album?.id === seriesId && Number.isSafeInteger(count) && count >= 2 && count <= MAX_ITEMS && ids.length === count && ids.every(id=>/^[a-z0-9]{11}$/i.test(id)) && new Set(ids).size === ids.length && known.length >= 2 && known.every(entry=>ids[entry.number-1] === entry.originalId);
    if (reliable) {
      const prefix = path.startsWith('/en/') ? '/en' : path.startsWith('/id/') ? '/id' : '';
      ids.forEach((id,index)=>{
        const number=index+1;
        if (!episodes.has(id) && episodes.size < MAX_ITEMS) episodes.set(id,{originalId:id,number,title:'Episode '+number,locked:null,url:ORIGIN+prefix+'/play/'+seriesId+'/'+id});
      });
    }
  }
  const expected = deferredAlbums.reduce((max,album)=>album?.id===seriesId && Number.isSafeInteger(Number(album.episode_updated_country)) ? Math.max(max,Number(album.episode_updated_country)) : max,0);
  let episodesComplete = !expected || episodes.size>=expected;
  if(!episodesComplete) {
    const extra=await fetchWeTVEpisodes(seriesId,path.startsWith('/en/')?'en':'id',fetcher,[...episodes.values()]);
    if(extra) {
      const byNumber=new Map([...episodes.values()].map(entry=>[entry.number,entry]));
      for(const entry of extra.episodes) {
        const existing=byNumber.get(entry.number);
        if(existing && existing.originalId!==entry.originalId) continue;
        if(existing) {if(entry.access) existing.access=entry.access;continue;}
        if(!episodes.has(entry.originalId) && episodes.size<MAX_ITEMS) {episodes.set(entry.originalId,entry);byNumber.set(entry.number,entry);}
      }
      episodesComplete=extra.complete && episodes.size>=expected;
    }
  }
  const list = [...episodes.values()].sort((a,b)=>a.number-b.number);
  return list.length ? {provider:'wetv',originalId:seriesId,title,synopsis,episodes:list,episodesComplete,playbackMode:'official_webview'} : {provider:'wetv',originalId:seriesId,title,synopsis,error:'provider_empty_or_changed'};
}

export async function getWeTVExplorePage(channel,access,language='id',offset=0,fetcher=fetch) {
  if(!Object.hasOwn(EXPLORE_CHANNELS,channel) || !Object.hasOwn(EXPLORE_ACCESS,access) || !['id','en'].includes(language) || !Number.isSafeInteger(offset) || offset<0 || offset>99990 || offset%30!==0) return {provider:'wetv',error:'invalid_filter'};
  const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),10000);
  try {
    const params=new URLSearchParams({first_category:EXPLORE_CHANNELS[channel][0],pay_status:EXPLORE_ACCESS[access][0],sort:'2',pageCtx:'from='+offset+'&size=30'});
    const response=await fetcher(ORIGIN+'/api/explorar?'+params,{headers:{Accept:'application/json',Cookie:'wetv_lang='+language},redirect:'manual',signal:controller.signal});
    if(!response.ok || response.redirected) return {provider:'wetv',error:'provider_unavailable'};
    const text=await response.text();if(text.length>1000000) return {provider:'wetv',error:'provider_response_too_large'};
    const data=JSON.parse(text);
    const selected=(key,value)=>Array.isArray(data.filters) && data.filters.some(f=>f.key===key && Array.isArray(f.options) && f.options.filter(o=>o.selected===true).length===1 && f.options.some(o=>o.value===value && o.selected===true));
    if(!selected('first_category',EXPLORE_CHANNELS[channel][0]) || !selected('pay_status',EXPLORE_ACCESS[access][0]) || !selected('sort','2') || !Array.isArray(data.items) || data.items.length>30 || typeof data.hasNextPage!=='boolean') return {provider:'wetv',error:'provider_filter_unverified'};
    if(data.hasNextPage && data.pageCtx!=='from='+(offset+30)+'&size=30') return {provider:'wetv',error:'provider_pagination_unverified'};
    const items=[],seen=new Set();
    for(const item of data.items) {
      const id=typeof item?.id==='string'?item.id:'';const title=cleanText(item?.title,240);
      if(!/^[a-z0-9]{8,40}$/i.test(id) || !title || !new RegExp('^/(?:id/|en/)?(?:album|play)/'+id+'/?$','i').test(item.href||'') || seen.has(id)) continue;
      const entry={provider:'wetv',originalId:id,title,sourceUrl:ORIGIN+'/'+language+'/play/'+id};
      try {const image=new URL(item.imageUrl);if(image.protocol==='https:' && ['wetv.vip','puui.wetvinfo.com','puui.qpic.cn','vcover-vt-pic.wetvinfo.com','vcover-vt-pic.puui.qpic.cn'].includes(image.hostname) && !image.username && !image.password && !image.port) entry.coverUrl=image.href;} catch {}
      seen.add(id);items.push(entry);
    }
    return {provider:'wetv',channel,access,items,offset,hasNextPage:data.hasNextPage,catalogSource:'official_explore'};
  } catch(error) {return {provider:'wetv',error:error?.name==='AbortError'?'provider_timeout':'provider_unavailable'};} finally {clearTimeout(timer);}
}
