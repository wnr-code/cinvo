const DAY=86400000;
const PROVIDERS=Object.freeze({netshort:/^[0-9]{1,30}$/,flickreels:/^[0-9]{1,30}$/,moboreels:/^[0-9]{6,21}$/,sereal:/^[0-9]{9,21}$/,shortmax:/^[0-9]{1,30}$/,reelshort:/^[0-9a-f]{24}$/i,wetv:/^[a-z0-9]{8,40}$/i});
export function validTrendingTitle(provider,id) {return Object.hasOwn(PROVIDERS,provider) && typeof id==='string' && PROVIDERS[provider].test(id)}
export async function addTrending(db,provider,id,now=Date.now()) {
 if(!validTrendingTitle(provider,id))throw new Error('invalid_title');
 const day=Math.floor(now/DAY);
 await db.prepare('INSERT INTO cinvo_trending_daily(day,provider,series_id,plays) VALUES (?,?,?,1) ON CONFLICT(day,provider,series_id) DO UPDATE SET plays=plays+1').bind(day,provider,id).run();
}
export async function readTrending(db,now=Date.now()) {
 const day=Math.floor(now/DAY);
 const result=await db.prepare('SELECT provider,series_id,SUM(plays) AS plays FROM cinvo_trending_daily WHERE day>=? AND day<=? GROUP BY provider,series_id ORDER BY plays DESC,provider ASC,series_id ASC LIMIT 50').bind(day-6,day).all();
 return (result.results||[]).filter(row=>validTrendingTitle(row.provider,row.series_id) && Number.isSafeInteger(row.plays) && row.plays>0).map(row=>({provider:row.provider,originalId:row.series_id,plays:row.plays}));
}
export async function cleanupTrending(db,now=Date.now()) {
 await db.prepare('DELETE FROM cinvo_trending_daily WHERE day<?').bind(Math.floor(now/DAY)-6).run();
}
async function cleanupIfDue(db,cache) {
 const key=new Request('https://cinvo.zevo.biz.id/_cinvo-trending-cleanup');
 try {if(cache && await cache.match(key))return;await cleanupTrending(db);if(cache)await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=3600'}}));}catch{}
}
export async function trendingRecord(request,env,ctx,cache=globalThis.caches?.default) {
 const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
 if(request.method!=='POST')return new Response(null,{status:405,headers:{...headers,Allow:'POST'}});
 const origin=request.headers.get('origin');if(origin && origin!=='https://cinvo.zevo.biz.id')return new Response(null,{status:403,headers});
 if(!env?.DONATION_DB || !ctx?.waitUntil || !cache)return new Response(null,{status:503,headers});
 const ip=request.headers.get('CF-Connecting-IP');if(!ip || ip.length>64)return new Response(null,{status:403,headers});
 if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type')||''))return new Response(null,{status:415,headers});
 if(Number(request.headers.get('content-length')||0)>128 || !request.body)return new Response(null,{status:413,headers});
 let body;
 try {
  const reader=request.body.getReader(),chunks=[];let length=0;
  while(true){const {done,value}=await reader.read();if(done)break;length+=value.length;if(length>128){await reader.cancel();return new Response(null,{status:413,headers})}chunks.push(value)}
  const bytes=new Uint8Array(length);let offset=0;for(const chunk of chunks){bytes.set(chunk,offset);offset+=chunk.length}body=JSON.parse(new TextDecoder().decode(bytes));
 }catch{return new Response(null,{status:400,headers})}
 if(!body || typeof body!=='object' || Array.isArray(body) || Object.keys(body).length!==2 || !validTrendingTitle(body.provider,body.id))return new Response(null,{status:400,headers});
 const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(ip));
 const hash=Array.from(new Uint8Array(digest),v=>v.toString(16).padStart(2,'0')).join('');
 const throttle=new Request('https://cinvo.zevo.biz.id/_trending-limit/'+hash);
 try {
  if(await cache.match(throttle))return new Response(null,{status:429,headers});
  await addTrending(env.DONATION_DB,body.provider,body.id);
  await cache.put(throttle,new Response('',{headers:{'Cache-Control':'public, max-age=30'}}));
  ctx.waitUntil(cleanupIfDue(env.DONATION_DB,cache));
  return new Response(null,{status:202,headers});
 }catch{return new Response(null,{status:503,headers})}
}
export async function trendingList(request,env,ctx,cache=globalThis.caches?.default) {
 const headers={'Cache-Control':'public, max-age=60','X-Content-Type-Options':'nosniff'};
 if(request.method!=='GET')return new Response(null,{status:405,headers:{...headers,Allow:'GET'}});
 if(!env?.DONATION_DB)return new Response(null,{status:503,headers:{'Cache-Control':'no-store'}});
 const key=new Request('https://cinvo.zevo.biz.id/_cinvo-trending-cache-v2');
 try {
  if(cache){const found=await cache.match(key);if(found)return found}
  const items=await readTrending(env.DONATION_DB);const response=Response.json({period:'seven_utc_days',items},{headers});
  if(cache && ctx?.waitUntil)ctx.waitUntil(cache.put(key,response.clone()).catch(()=>{}));
  if(ctx?.waitUntil)ctx.waitUntil(cleanupIfDue(env.DONATION_DB,cache));
  return response;
 }catch{return new Response(null,{status:503,headers:{'Cache-Control':'no-store'}})}
}
