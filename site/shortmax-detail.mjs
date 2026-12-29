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
 const result={provider:'shortmax',originalId:id,title:'',synopsis:'',episodes:[]};let canonicalMatches=false;const nums=new Set();
 return {
  meta(el){const property=el.getAttribute('property')||'',value=el.getAttribute('content')||'';if(property==='og:title')result.title=decodeEntities(value).trim().slice(0,240);if(property==='og:description')result.synopsis=decodeEntities(value).trim().slice(0,4000);if(property==='og:url'){try{const u=new URL(value);canonicalMatches=u.origin===ORIGIN && safePath(u.pathname,'drama')?.decoded===safePath(expectedPath,'drama')?.decoded && !u.search && !u.hash}catch{}}},
  episode(el){const href=el.getAttribute('href')||'',match=safePath(href,'episode');if(!match || match.id!==id)return;const number=Number(match.number);if(Number.isSafeInteger(number)&&number>0&&number<=10000)nums.add(number)},
  finish(){result.episodes=[...nums].sort((a,b)=>a-b).map(number=>({originalId:null,number,locked:null}));return canonicalMatches&&result.title&&result.episodes.length?result:{error:'provider_empty_or_changed'}}
 }
}
export async function getShortmaxDetail(path, fetcher=fetch, Rewriter=globalThis.HTMLRewriter) {
 const match=safePath(path,'drama');if(!match)return {error:'invalid_path'};
 const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
 try{
  let next=ORIGIN+path,r;
  for(let i=0;i<=3;i++){r=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});if(![301,302,303,307,308].includes(r.status))break;if(i===3||!r.headers.get('location'))return {error:'provider_redirect_invalid'};const target=new URL(r.headers.get('location'),next);if(target.origin!==ORIGIN||target.username||target.password)return {error:'provider_redirect_external'};next=target.href}
  if(!r.ok||!r.body||!Rewriter)return {error:'provider_unavailable'};if(Number(r.headers.get('content-length')||0)>MAX)return {error:'provider_response_too_large'};
  const reader=r.body.getReader(),chunks=[];let size=0;for(;;){const{done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>MAX){await reader.cancel();return {error:'provider_response_too_large'}}chunks.push(value)}const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.byteLength}
  const handler=createShortmaxDetailHandler(match.id,path);const output=new Rewriter().on('meta[property]',{element:e=>handler.meta(e)}).on('a.episode[href]',{element:e=>handler.episode(e)}).transform(new Response(bytes,{headers:{'content-type':'text/html; charset=utf-8'}}));await output.arrayBuffer();return handler.finish();
 }catch{return {error:'provider_unavailable'}}finally{clearTimeout(timer)}
}
