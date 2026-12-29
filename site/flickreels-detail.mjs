// Public FlickReels episode data only; preserve the source's chapter and lock flags.
const ORIGIN='https://www.flickreels.net', MAX=2_000_000;
function validPath(path){
 if(typeof path!=='string'||path.length>500||/[?#\\\x00-\x1f%]/.test(path))return null;
 const m=/^\/(id\/)?playlist\/([a-z0-9-]{1,200})\/([0-9]{1,30})\/episode-1\/?$/i.exec(path);
 return m?{slug:m[2],id:m[3],base:`/${m[1]||''}playlist/${m[2]}/${m[3]}/episode-1`}:null;
}
export function parseFlickreelsDetail(html,expectedId,expectedNumber=1){
 if(typeof html!=='string'||html.length>MAX||typeof expectedId!=='string'||!/^[0-9]{1,30}$/.test(expectedId)||!Number.isSafeInteger(expectedNumber))return null;
 const m=html.match(/<script\b(?=[^>]*\bid=["']__NUXT_DATA__["'])[^>]*>([\s\S]*?)<\/script\s*>/i);let table;
 try{table=JSON.parse(m?.[1]);if(!Array.isArray(table)||table.length>100000)throw Error()}catch{return null}
 const ref=i=>Number.isSafeInteger(i)&&i>=0&&i<table.length?table[i]:undefined;
 for(const obj of table){
  if(!obj||typeof obj!=='object'||Array.isArray(obj)||String(ref(obj.playlet_id))!==expectedId||!Object.hasOwn(obj,'list'))continue;
  const rawList=ref(obj.list),title=ref(obj.title);if(!Array.isArray(rawList)||typeof title!=='string'||!title.trim())continue;
  const episodes=[],seen=new Set();
  for(const ix of rawList.slice(0,1000)){let ch=ref(ix);if(!ch||typeof ch!=='object')continue;const id=String(ref(ch.chapter_id)??''),number=ref(ch.chapter_num),lock=ref(ch.is_lock);if(!/^[0-9]{1,30}$/.test(id)||!Number.isSafeInteger(number)||number<1||seen.has(id))continue;seen.add(id);episodes.push({originalId:id,number,locked:lock===1?true:lock===0?false:null})}
  if(!episodes.length)return null;
  const intro=ref(obj.introduce),result={provider:'flickreels',originalId:expectedId,title:title.trim().slice(0,240),synopsis:typeof intro==='string'?intro.slice(0,4000):'',episodes};
  const episode=episodes.find(e=>e.number===expectedNumber);
  if(episode?.locked===false){
   for(const candidate of table){
    if(!candidate||typeof candidate!=='object'||Array.isArray(candidate)||!Object.hasOwn(candidate,'hls_url'))continue;
    if(String(ref(candidate.chapter_id))!==episode.originalId||ref(candidate.chapter_num)!==episode.number)continue;
    try{const u=new URL(ref(candidate.hls_url));if(u.protocol==='https:'&&u.hostname==='zshipricf.farsunpteltd.net'&&!u.port&&!u.username&&!u.password&&u.pathname.toLowerCase().endsWith('.m3u8'))result.playback={originalId:episode.originalId,url:u.href,format:'hls'};}catch{}
    break;
   }
  }
  return result;
 }
 return null;
}
async function fetchEpisode(path,number,fetcher){
 const target=validPath(path);if(!target)return {error:'invalid_path'};
 if(!Number.isSafeInteger(number)||number<1||number>1000)return {error:'invalid_episode'};
 const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),10000);
 try{
  let next=ORIGIN+target.base.replace(/episode-1$/,'episode-'+number),r;
  for(let i=0;i<=3;i++){
   r=await fetcher(next,{headers:{Accept:'text/html'},redirect:'manual',signal:controller.signal});
   if(![301,302,303,307,308].includes(r.status))break;
   if(i===3||!r.headers.get('location'))return {error:'provider_redirect_invalid'};
   const dest=new URL(r.headers.get('location'),next);if(dest.origin!==ORIGIN||dest.username||dest.password||dest.pathname!==new URL(next).pathname)return {error:'provider_redirect_external'};next=dest.href;
  }
  if(!r.ok||!r.body)return {error:'provider_unavailable'};
  if(Number(r.headers.get('content-length')||0)>MAX)return {error:'provider_response_too_large'};
  const reader=r.body.getReader(),chunks=[];let size=0;for(;;){const{done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>MAX){await reader.cancel();return {error:'provider_response_too_large'}}chunks.push(value)}const bytes=new Uint8Array(size);let pos=0;for(const c of chunks){bytes.set(c,pos);pos+=c.byteLength}
  return parseFlickreelsDetail(new TextDecoder().decode(bytes),target.id,number)||{error:'provider_empty_or_changed'};
 }catch{return {error:'provider_unavailable'}}finally{clearTimeout(timer)}
}
export async function getFlickreelsDetail(path,fetcher=fetch){return fetchEpisode(path,1,fetcher)}
export async function getFlickreelsPlayback(path,number,fetcher=fetch){
 const detail=await getFlickreelsDetail(path,fetcher);if(detail.error)return detail;
 const ep=detail.episodes.find(e=>e.number===number);if(!ep)return {error:'episode_not_found'};if(ep.locked===true)return {error:'source_locked'};if(ep.locked!==false)return {error:'access_unknown'};
 const page=detail.playback?.originalId===ep.originalId?detail:await fetchEpisode(path,number,fetcher);if(page.error)return page;
 const checked=page.episodes.find(e=>e.originalId===ep.originalId&&e.number===number);if(checked?.locked!==false||page.playback?.originalId!==ep.originalId)return {error:'video_unavailable'};
 return {provider:'flickreels',originalId:detail.originalId,episodeId:ep.originalId,number,url:page.playback.url,format:'hls'};
}
