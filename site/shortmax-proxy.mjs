
import {getShortmaxDetail} from './shortmax-detail.mjs';
const ORIGIN='https://www.shorttv.live', CDN='akamai-static.shorttv.live', MAX=2_000_000, TTL=60_000;

const caches=new WeakMap();
const NO_STORE={'Cache-Control':'no-store'};
const fail=(status,message,reason)=>{if(reason)console.warn('shortmax_proxy',reason);return new Response(message,{status,headers:NO_STORE})};
function parsePath(path){if(typeof path!=='string'||path.length>1500||/[?#\\\x00-\x1f]/.test(path))return null;try{const d=decodeURIComponent(path).normalize('NFC'),m=/^\/(id\/)?drama\/([^/\\?#%\x00-\x1f]{1,400})-([0-9]{1,30})\/?$/u.exec(d);return m?{id:m[3],episodePath:`/${m[1]||''}episode/${m[2]}-${m[3]}`}:null}catch{return null}}
async function textResponse(fetcher,url,limit,signal){
 let r;
 for(let hop=0;;hop++){
  r=await fetcher(url,{redirect:'manual',signal});
  if(![301,302,303,307,308].includes(r.status))break;

  const location=r.headers.get('location'),next=location?new URL(location,url):null;
  if(hop===3||!next||!['https://www.shorttv.live','https://'+CDN].includes(next.origin)||!['https://www.shorttv.live','https://'+CDN].includes(new URL(url).origin)||next.username||next.password||next.port)throw Error('redirect_refused');
  url=next.href;
 }
 if(!r.ok||!r.body)throw Error('upstream_'+r.status);
 if(Number(r.headers.get('content-length')||0)>limit)throw Error('large');
 let n=0;const parts=[],reader=r.body.getReader();
 for(;;){const {done,value}=await reader.read();if(done)break;n+=value.byteLength;if(n>limit){await reader.cancel();throw Error('large')}parts.push(value)}
 const bytes=new Uint8Array(n);let offset=0;for(const x of parts){bytes.set(x,offset);offset+=x.byteLength}
 return new TextDecoder().decode(bytes);
}
export function parseOpenMedia(html,id,number){
 if(typeof html!=='string'||html.length>MAX)return null;let a;try{const m=html.match(/<script\b(?=[^>]*\bid=["']__NUXT_DATA__["'])[^>]*>([\s\S]*?)<\/script\s*>/i);a=JSON.parse(m?.[1]);if(!Array.isArray(a)||a.length>100000)return null}catch{return null}const ref=i=>Number.isSafeInteger(i)&&i>=0&&i<a.length?a[i]:undefined;
 for(const d of a){if(!d||typeof d!=='object'||Array.isArray(d)||String(ref(d.shortPlayId))!==id||!Object.hasOwn(d,'episodeList'))continue;const list=ref(d.episodeList);if(!Array.isArray(list))continue;for(const ix of list.slice(0,1000)){const e=ref(ix);if(!e||ref(e.episodeNum)!==number)continue;try{const raw=ref(e.encryptedVideoUrl);if(typeof raw!=='string'||!raw.startsWith('{'))return null;const urls=JSON.parse(raw),u=new URL(urls.video_720||urls.video_480);if(u.protocol==='https:'&&u.hostname===CDN&&!u.port&&!u.username&&!u.password&&u.pathname.endsWith('.m3u8'))return u.href}catch{}return null}return null}return null;
}
export async function handleShortmaxProxy(request,fetcher=fetch,Rewriter=globalThis.HTMLRewriter){
 if(request.method!=='GET')return new Response('Method Not Allowed',{status:405,headers:{Allow:'GET'}});
 const req=new URL(request.url),path=req.searchParams.get('path'),raw=req.searchParams.get('episode');
 const spec=parsePath(path),n=typeof raw==='string'&&/^[1-9][0-9]{0,3}$/.test(raw)?Number(raw):NaN;
 if(!spec||!Number.isSafeInteger(n)||n>1000)return fail(400,'Invalid request');
 if(!caches.has(fetcher))caches.set(fetcher,new Map());
 const cache=caches.get(fetcher),key=path+'|'+n,isPlaylist=req.pathname.endsWith('.m3u8');
 let found=cache.get(key);if(found&&Date.now()-found.at>TTL)found=null;
 const controller=new AbortController();let timer;
 try{
  const detail=await getShortmaxDetail(path,fetcher,Rewriter);
  if(detail.error){cache.delete(key);return fail(503,'Source unavailable','detail_'+detail.error)}
  const episode=detail.episodes.find(e=>e.number===n);
  if(!episode){cache.delete(key);return fail(404,'Not found')}
  if(episode.locked!==false){cache.delete(key);return fail(403,'Unavailable')}
  if(!found){
   timer=setTimeout(()=>controller.abort(),12000);
   const page=await textResponse(fetcher,ORIGIN+encodeURI(spec.episodePath+'-'+n),MAX,controller.signal),media=parseOpenMedia(page,spec.id,n);
   if(!media)return fail(503,'Video unavailable','media_not_found');
   let playlist=await textResponse(fetcher,media,131072,controller.signal),playlistUrl=media;
   if(!playlist.startsWith('#EXTM3U'))return fail(503,'Unsupported playlist','invalid_playlist');
   const variantsFor=(body,base)=>{
    const lines=body.split(/\r?\n/),variants=[];
    for(let i=0;i<lines.length;i++){
     const line=lines[i].trim();
     if(!line.startsWith('#EXT-X-STREAM-INF:'))continue;
     const next=lines.slice(i+1).find(x=>x.trim()&&!x.trim().startsWith('#'));
     if(!next)continue;
     const bandwidth=Number(/(?:^|[:,])BANDWIDTH=(\d+)/.exec(line)?.[1]||0),u=new URL(next.trim(),base);
     if(u.protocol==='https:'&&u.hostname===CDN&&!u.username&&!u.password&&!u.port&&u.pathname.toLowerCase().endsWith('.m3u8'))variants.push({url:u.href,bandwidth});
    }
    return variants;
   };
   for(let depth=0;depth<3;depth++){
    if(/URI\s*=/.test(playlist))return fail(503,'Unsupported playlist','playlist_tags '+[...new Set(playlist.match(/^#EXT[A-Z0-9-]*/gm))].join(','));
    const variants=variantsFor(playlist,playlistUrl);
    if(!variants.length)break;
    variants.sort((a,b)=>b.bandwidth-a.bandwidth);
    playlistUrl=variants[0].url;
    playlist=await textResponse(fetcher,playlistUrl,131072,controller.signal);
    if(!playlist.startsWith('#EXTM3U'))return fail(503,'Unsupported playlist','invalid_variant_playlist');
    if(depth===2&&variantsFor(playlist,playlistUrl).length)return fail(503,'Unsupported playlist','playlist_nesting_limit');
   }
   if(/URI\s*=/.test(playlist))return fail(503,'Unsupported playlist','playlist_tags '+[...new Set(playlist.match(/^#EXT[A-Z0-9-]*/gm))].join(','));
   const entries=[],lines=playlist.split(/\r?\n/);
   for(const line of lines){const t=line.trim();if(!t||t.startsWith('#'))continue;const u=new URL(t,playlistUrl);if(u.protocol!=='https:'||u.hostname!==CDN||u.username||u.password||u.port||u.pathname.toLowerCase().endsWith('.m3u8'))throw Error('invalid_entry');entries.push(u.href);if(entries.length>2000)throw Error('large')}
   if(!entries.length)return fail(503,'Unsupported playlist','empty_media_playlist');
   found={at:Date.now(),lines,entries};
   if(cache.size>=100)cache.delete(cache.keys().next().value);
   cache.set(key,found);clearTimeout(timer);
  }
  if(isPlaylist){let i=0;const out=found.lines.map(line=>{const t=line.trim();if(!t||t.startsWith('#'))return line;const q=new URLSearchParams({path,episode:String(n),index:String(i++),version:'1'});return '/api/v1/providers/shortmax/segment?'+q}).join('\n');return new Response(out,{headers:{'Content-Type':'application/vnd.apple.mpegurl','X-Content-Type-Options':'nosniff',...NO_STORE}})}
  const index=req.searchParams.get('index');
  if(typeof index!=='string'||!/^(0|[1-9][0-9]{0,3})$/.test(index)||Number(index)>=found.entries.length)return fail(400,'Invalid segment');
  const headers={},range=request.headers.get('Range');if(range&&/^bytes=[0-9]+-[0-9]*$/.test(range))headers.Range=range;
  timer=setTimeout(()=>controller.abort(),12000);
  let target=found.entries[Number(index)],up;
  for(let hop=0;hop<=3;hop++){
   up=await fetcher(target,{headers,redirect:'manual',signal:controller.signal});
   if(![301,302,303,307,308].includes(up.status))break;
   const location=up.headers.get('location'),next=location?new URL(location,target):null;
   if(hop===3||!next||next.protocol!=='https:'||next.hostname!==CDN||next.username||next.password||next.port)throw Error('segment_redirect_refused');
   target=next.href;
  }
  if(!up.ok||!up.body){cache.delete(key);return fail(503,'Source unavailable','segment_'+up.status)}
  const out={'Content-Type':up.headers.get('content-type')||'application/octet-stream','X-Content-Type-Options':'nosniff',...NO_STORE};
  for(const k of ['content-range','content-length','accept-ranges']){const v=up.headers.get(k);if(v)out[k]=v}
  return new Response(up.body,{status:up.status,headers:out});
 }catch(error){return fail(503,'Source unavailable',error instanceof Error?error.message:'request_failed')}finally{clearTimeout(timer)}
}
