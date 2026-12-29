// Read public ShortMax page metadata; no media extraction and no arbitrary upstream URL.
import { decodeEntities } from './netshort-catalog.mjs';
const ORIGIN='https://www.shorttv.live', MAX=2_000_000;
function safePath(value, type) {
 if(typeof value!=='string'||value.length>1500||/[?#\\\x00-\x1f]/.test(value))return null;
 try {
  const decoded=decodeURIComponent(value).normalize('NFC');
  const pattern=type==='drama'?/^\/(?:id\/)?drama\/([^/\\?#%\x00-\x1f]{1,400})-([0-9]{1,30})\/?$/u:/^\/(?:id\/)?episode\/([^/\\?#%\x00-\x1f]{1,400})-([0-9]{1,30})-([0-9]{1,5})\/?$/u;
  const m=pattern.exec(decoded);if(!m)return null;
  return {decoded:decoded.replace(/\/$/,''),id:m[2],number:m[3]};
 }catch{return null}
}
export function createShortmaxDetailHandler(id, expectedPath) {
 const result={provider:'shortmax',originalId:id,title:'',synopsis:'',episodes:[]};let canonicalMatches=false,nuxt='';const nums=new Set();
 return {
  meta(el){const property=el.getAttribute('property')||'',value=el.getAttribute('content')||'';if(property==='og:title')result.title=decodeEntities(value).trim().slice(0,240);if(property==='og:description')result.synopsis=decodeEntities(value).trim().slice(0,4000);if(property==='og:url'){try{const u=new URL(value);canonicalMatches=u.origin===ORIGIN && safePath(u.pathname,'drama')?.decoded===safePath(expectedPath,'drama')?.decoded && !u.search && !u.hash}catch{}}},
  episode(el){const href=el.getAttribute('href')||'',match=safePath(href,'episode');if(!match || match.id!==id)return;const number=Number(match.number);if(Number.isSafeInteger(number)&&number>0&&number<=10000)nums.add(number)},
  nuxt(chunk){if(nuxt.length<=MAX)nuxt+=chunk.text},
  finish(){
   if(nuxt.length<=MAX){try{const table=JSON.parse(nuxt);if(Array.isArray(table)&&table.length<=100000){const ref=i=>Number.isSafeInteger(i)&&i>=0&&i<table.length?table[i]:undefined;for(const entry of table){if(!entry||typeof entry!=='object'||Array.isArray(entry)||String(ref(entry.shortPlayId))!==id||!Object.hasOwn(entry,'episodeList'))continue;const list=ref(entry.episodeList);if(!Array.isArray(list))continue;for(const i of list.slice(0,1000)){const ep=ref(i),n=ep&&ref(ep.episodeNum);if(Number.isSafeInteger(n)&&n>0&&n<=10000)nums.add(n)}break}}}catch{}}
   result.episodes=[...nums].sort((a,b)=>a-b).map(number=>({originalId:null,number,locked:null}));return canonicalMatches&&result.title&&result.episodes.length?result:{error:'provider_empty_or_changed'}}
 }
}
// Read access indicators directly from the provider's first-episode list.
export function createShortmaxEpisodeStatusHandler(id, expectedPath) {
 const statuses=new Map(),expected=safePath(expectedPath,'episode');let canonicalMatches=false;
 return {
  meta(el){if(el.getAttribute('property')!=='og:url')return;try{const u=new URL(el.getAttribute('content'));canonicalMatches=u.origin===ORIGIN&&!u.search&&!u.hash&&safePath(u.pathname,'episode')?.decoded===expected?.decoded}catch{}},
  episode(el){
   const item=safePath(el.getAttribute('href'),'episode');if(!expected||!item||item.id!==id||item.decoded.replace(/-[0-9]+$/,'')!==expected.decoded.replace(/-[0-9]+$/,''))return;
   const classes=(el.getAttribute('class')||'').split(/\s+/).filter(Boolean);if(!classes.includes('all-episodes-list-item')||classes.some(c=>!['all-episodes-list-item','locked','active'].includes(c)))return;
   const n=Number(item.number),locked=classes.includes('locked');if(!Number.isSafeInteger(n)||n<1||n>10000)return;
   if(statuses.has(n)&&statuses.get(n)!==locked)statuses.set(n,null);else if(!statuses.has(n))statuses.set(n,locked);
  },
  finish(){return canonicalMatches?statuses:new Map()}
 }
}
async function readSource(path,fetcher,signal) {
 let next=ORIGIN+path,r;
 for(let i=0;i<=3;i++){
  r=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal});
  if(![301,302,303,307,308].includes(r.status))break;
  if(i===3||!r.headers.get('location'))return {error:'provider_redirect_invalid'};
  const target=new URL(r.headers.get('location'),next);if(target.origin!==ORIGIN||target.username||target.password)return {error:'provider_redirect_external'};next=target.href;
 }
 if(!r.ok||!r.body)return {error:'provider_unavailable'};
 if(Number(r.headers.get('content-length')||0)>MAX)return {error:'provider_response_too_large'};
 const reader=r.body.getReader(),chunks=[];let size=0;for(;;){const{done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>MAX){await reader.cancel();return {error:'provider_response_too_large'}}chunks.push(value)}const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.byteLength}return {bytes};
}
export async function getShortmaxDetail(path, fetcher=fetch, Rewriter=globalThis.HTMLRewriter) {
 const match=safePath(path,'drama');if(!match)return {error:'invalid_path'};
 const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
 try{
  const source=await readSource(path,fetcher,controller.signal);if(source.error)return source;if(!Rewriter)return {error:'provider_unavailable'};
  const handler=createShortmaxDetailHandler(match.id,path);const output=new Rewriter().on('meta[property]',{element:e=>handler.meta(e)}).on('a.episode[href]',{element:e=>handler.episode(e)}).on('script#__NUXT_DATA__',{text:t=>handler.nuxt(t)}).transform(new Response(source.bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));await output.arrayBuffer();
  const result=handler.finish();if(result.error)return result;
  // Failure to read source indicators leaves access unknown rather than guessing.
  try{
   const episodePath=match.decoded.replace(/^(\/id)?\/drama\//,(_all,locale)=>(locale||'')+'/episode/')+'-1';
   const episodeSource=await readSource(episodePath,fetcher,controller.signal);
   if(!episodeSource.error){const access=createShortmaxEpisodeStatusHandler(match.id,episodePath);const transformed=new Rewriter().on('meta[property]',{element:e=>access.meta(e)}).on('a.all-episodes-list-item[href]',{element:e=>access.episode(e)}).transform(new Response(episodeSource.bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));await transformed.arrayBuffer();const statuses=access.finish();for(const episode of result.episodes)if(statuses.has(episode.number))episode.locked=statuses.get(episode.number)}
  }catch{}
  return result;
 }catch{return {error:'provider_unavailable'}}finally{clearTimeout(timer)}
}
