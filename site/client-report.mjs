import {reportServerFailure} from './report-relay.mjs';
import {addReportAggregate,aggregateEligible} from './report-aggregate.mjs';



const EVENTS = new Set(['android_crash','android_caption_failure','android_video_failure','android_shortmax_video_failure','android_netshort_video_failure','android_flickreels_video_failure','android_reelshort_video_failure','android_reelshort_client_fetch_failure','android_moboreels_video_failure','android_sereal_video_failure','android_image_failure','android_caption_speech_model_failure','android_caption_speech_recognition_failure','android_caption_translation_model_failure','android_caption_translation_inference_failure','android_caption_translation_empty_result','android_subtitle_track_failure','android_wetv_video_failure']);
const MAX_BODY = 128;
const STAGES = new Set(['source','player','first_frame','web_page','quality','login']);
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
  if(!body || typeof body!=='object' || Array.isArray(body) || Object.keys(body).some(k=>!['event','version','stage'].includes(k)) || !EVENTS.has(body.event) || (body.stage!==undefined && (!body.event.includes('video_failure') || !STAGES.has(body.stage))) || (body.version!==undefined && (typeof body.version!=='string' || !/^[0-9]{1,4}(?:\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,20})?$/.test(body.version)))) return new Response(null,{status:400,headers});


  const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(ip));
  const hash=Array.from(new Uint8Array(digest),x=>x.toString(16).padStart(2,'0')).join('');
  const stage=body.stage || 'unspecified';
  const key=new Request('https://cinvo.zevo.biz.id/_report-limit/'+body.event+'/'+stage+'/'+hash);
  const categoryKey=new Request('https://cinvo.zevo.biz.id/_report-category/'+body.event+'/'+stage);
  try {
    if(await cache.match(key)) return new Response(null,{status:429,headers});
    if(aggregateEligible(body.event)) {
      if(!env.DONATION_DB) return new Response(null,{status:503,headers});
      await addReportAggregate(env.DONATION_DB,body.event,body.stage,body.version);
      await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=3600'}}));
      return new Response(null,{status:202,headers});
    }
    if(await cache.match(categoryKey)) return new Response(null,{status:429,headers});
    const result=await reportServerFailure(body.event,env,Date.now(),fetch,15000,body.version,body.stage);
    if(!result.sent) return new Response(null,{status:503,headers});
    await cache.put(categoryKey,new Response('',{headers:{'Cache-Control':'public, max-age=300'}}));
    await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=3600'}}));
    return new Response(null,{status:202,headers});
  } catch { return new Response(null,{status:503,headers}); }
}
