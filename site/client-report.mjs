import {reportServerFailure} from './report-relay.mjs';

// Reports contain only a predefined event category; never accept URLs, stack traces,
// device identifiers, user-entered messages, or playback credentials from clients.
const EVENTS = new Set(['android_crash','android_caption_failure','android_video_failure','android_shortmax_video_failure','android_netshort_video_failure','android_flickreels_video_failure','android_reelshort_video_failure','android_reelshort_client_fetch_failure','android_moboreels_video_failure','android_sereal_video_failure','android_image_failure']);
const MAX_BODY = 128;
export async function clientReport(request, env, ctx, cache = globalThis.caches?.default) {
  const headers = {'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
  if(request.method !== 'POST') return new Response(null,{status:405,headers:{...headers,Allow:'POST'}});
  const origin=request.headers.get('origin');
  if(origin && origin !== 'https://cinvo.zevo.biz.id') return new Response(null,{status:403,headers});
  if(!env?.LAPORAN_APP_KEY || !ctx?.waitUntil || !cache) return new Response(null,{status:503,headers});
  const ip=request.headers.get('CF-Connecting-IP');
  if(!ip || ip.length>64) return new Response(null,{status:403,headers});
  if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type')||'')) return new Response(null,{status:415,headers});
  if(Number(request.headers.get('content-length')||0)>MAX_BODY || !request.body) return new Response(null,{status:413,headers});
  let body;
  try {
    const reader=request.body.getReader(); let size=0; const chunks=[];
    while(true) { const {done,value}=await reader.read(); if(done)break; size+=value.length; if(size>MAX_BODY){await reader.cancel();return new Response(null,{status:413,headers})} chunks.push(value); }
    const data=new Uint8Array(size);let offset=0;for(const c of chunks){data.set(c,offset);offset+=c.length}
    body=JSON.parse(new TextDecoder().decode(data));
  } catch { return new Response(null,{status:400,headers}); }
  if(!body || typeof body!=='object' || Array.isArray(body) || Object.keys(body).some(k=>!['event','version'].includes(k)) || !EVENTS.has(body.event) || (body.version!==undefined && (typeof body.version!=='string' || !/^[0-9]{1,4}(?:\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,20})?$/.test(body.version)))) return new Response(null,{status:400,headers});
  // Best-effort per-IP/category cooldown in Cloudflare cache. The reporting
  // service additionally deduplicates globally by category and hourly bucket.
  const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(ip));
  const hash=Array.from(new Uint8Array(digest),x=>x.toString(16).padStart(2,'0')).join('');
  const key=new Request('https://cinvo.zevo.biz.id/_report-limit/'+body.event+'/'+hash);
  const categoryKey=new Request('https://cinvo.zevo.biz.id/_report-category/'+body.event);
  try {
    if(await cache.match(key) || await cache.match(categoryKey)) return new Response(null,{status:429,headers});
    const result=await reportServerFailure(body.event,env,Date.now(),fetch,15000,body.version);
    if(!result.sent) return new Response(null,{status:503,headers});
    await cache.put(categoryKey,new Response('',{headers:{'Cache-Control':'public, max-age=300'}}));
    await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=3600'}}));
    return new Response(null,{status:202,headers});
  } catch { return new Response(null,{status:503,headers}); }
}
