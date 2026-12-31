import {flickreelsCovers as extractFlickreelsCovers} from "./source-cover-metadata.mjs";
import { decodeEntities } from './netshort-catalog.mjs';
const CONFIG = Object.freeze({
  shortmax:{origin:'https://www.shorttv.live',prefix:'/drama/',homePath:'/id/',imageHosts:['akamai-static.shorttv.live','shortweb-banner.shorttv.live']},
  flickreels:{origin:'https://www.flickreels.net',prefix:'/movie/',homePath:'/id/',imageHosts:['zshipubcf.farsunpteltd.com']},
});
export function createPublicCatalogHandler(provider) {
  const config=CONFIG[provider];
  if (!config) throw new TypeError('Unsupported provider');
  const items=new Map(); let current=null;
  return {
    items,
    element(el) {
      const href=el.getAttribute('href') || '';
      if (href.startsWith('//') || href.length>512 || (!href.startsWith(config.prefix) && !(provider==='flickreels' && /^\/(?:id\/)?playlist\//.test(href)) && !(provider==='shortmax' && /^\/(?:id\/)?(?:drama|episode)\//.test(href)))) return;
      let url; try {url=new URL(href,config.origin)} catch {return}
      if (url.origin!==config.origin || url.search || url.hash) return;
      const isEpisode=provider==='shortmax' && /^\/(?:id\/)?episode\//.test(url.pathname);
      const match=provider==='flickreels' && /^\/(?:id\/)?playlist\//.test(url.pathname) ? /^\/(?:id\/)?playlist\/[^/]+\/([0-9]+)\/episode-[0-9]+\/?$/.exec(url.pathname) : isEpisode ? /-([0-9]+)-[0-9]+\/?$/.exec(url.pathname) : /-([0-9]+)\/?$/.exec(url.pathname); if(!match)return;
      const path = isEpisode ? url.pathname.replace(/^(\/id)?\/episode\//,(_all,locale)=>(locale||'')+'/drama/').replace(/-[0-9]+\/?$/,'') : url.pathname;
      const entry={id:match[1],path,text:'',alt:'',cover:null,isEpisode};current=entry;
      el.onEndTag(()=>{
        const title=decodeEntities(entry.isEpisode ? entry.alt : (entry.text || entry.alt)).replace(/\s+/g,' ').trim();
        const old=items.get(entry.id);
        if(title && title.length<=240 && !old) items.set(entry.id,{provider,originalId:entry.id,title,sourceUrl:config.origin+entry.path,...(entry.cover?{coverUrl:entry.cover}:{})});
        else if(old && entry.cover && !old.coverUrl) old.coverUrl=entry.cover;
        if(current===entry)current=null;
      });
    },
    text(chunk){if(current&&current.text.length<=1024)current.text+=chunk.text},
    image(el){
      if(!current)return;const src=el.getAttribute('src')||'';
      try{let u=new URL(src,config.origin);if(u.protocol==='https:'&&config.imageHosts.includes(u.hostname)&&!u.username&&!u.password)current.cover=u.href}catch{}
      current.alt=el.getAttribute('alt')||'';
    }
  };
}
export async function getPublicCatalog(provider,fetcher=fetch,Rewriter=globalThis.HTMLRewriter,language='id') {
  const cfg=CONFIG[provider];if(!cfg)return {error:'unsupported_provider'};
  const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),10000);
  try {
    let next=cfg.origin+(language==='en'?'/':(cfg.homePath||'/'));let upstream;
    for(let i=0;i<=3;i++){
      upstream=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
      if(![301,302,303,307,308].includes(upstream.status))break;
      if(i===3)return {error:'provider_redirect_limit'};
      const location=upstream.headers.get('location');if(!location)return {error:'provider_redirect_invalid'};
      const target=new URL(location,next);if(target.origin!==cfg.origin)return {error:'provider_redirect_external'};next=target.href;
    }
    if(!upstream.ok)return {error:'provider_unavailable',upstreamStatus:upstream.status};
    if(!upstream.body||!Rewriter)return {error:'provider_unavailable'};
    if(Number(upstream.headers.get('content-length')||0)>2000000)return {error:'provider_response_too_large'};
    const reader=upstream.body.getReader();const parts=[];let size=0;
    for(;;){const{done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>2000000){await reader.cancel();return {error:'provider_response_too_large'}}parts.push(value)}
    const bytes=new Uint8Array(size);let offset=0;for(const p of parts){bytes.set(p,offset);offset+=p.byteLength}
    const handler=createPublicCatalogHandler(provider);let nuxt='';
    const output=new Rewriter().on('a[href]',handler).on('a[href] img',{element:e=>handler.image(e)}).on('script[id="__NUXT_DATA__"]',{text(c){if(nuxt.length<=1000000)nuxt+=c.text}}).transform(new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));
    await output.arrayBuffer();const items=Array.from(handler.items.values());
    if(provider==='flickreels') {const covers=extractFlickreelsCovers(nuxt);for(const item of items){const cover=covers.get(item.originalId);if(cover)item.coverUrl=cover}}
    return items.length?{provider,items}:{error:'provider_empty_or_changed'};
  }catch{return {error:'provider_unavailable'}}finally{clearTimeout(timer)}
}
