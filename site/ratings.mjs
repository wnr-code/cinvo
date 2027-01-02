import {readSession} from './session-core.mjs';
import {createRemoteJWKSet, jwtVerify} from './vendor/jose.mjs';

const keys=createRemoteJWKSet(new URL('https://www.googleapis.com/oauth2/v3/certs'));
const OPTIONS=new Set(['easy','design','selection','smooth','slow','playback','subtitle','missing']);
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const json=(body,status=200)=>Response.json(body,{status,headers});
const validConfig=env=>Boolean(env?.CINVO_RATINGS_DB && typeof env.RATING_GOOGLE_WEB_CLIENT_ID==='string' && /^[0-9]+-[a-z0-9-]+\.apps\.googleusercontent\.com$/.test(env.RATING_GOOGLE_WEB_CLIENT_ID) && typeof env.RATING_HMAC_KEY==='string' && env.RATING_HMAC_KEY.length>=32);
export async function verifyGoogleIdentity(token,clientId) {
 const {payload}=await jwtVerify(token,keys,{issuer:['https://accounts.google.com','accounts.google.com'],audience:clientId,algorithms:['RS256'],requiredClaims:['sub','iat','exp'],maxTokenAge:'1h'});
 if(typeof payload.sub!=='string' || !/^[0-9]{1,255}$/.test(payload.sub))throw new Error('bad_sub');
 return {sub:payload.sub,name:typeof payload.name==='string'?payload.name:'',picture:typeof payload.picture==='string'?payload.picture:null};
}
async function verifyGoogle(token,clientId) { return (await verifyGoogleIdentity(token,clientId)).sub }
export async function accountKey(sub,secret) {
 const enc=new TextEncoder();const key=await crypto.subtle.importKey('raw',enc.encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);
 const out=await crypto.subtle.sign('HMAC',key,enc.encode('cinvo-rating-v1:'+sub));
 return Array.from(new Uint8Array(out),x=>x.toString(16).padStart(2,'0')).join('');
}
async function readBody(request) {
 if(!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type')||''))throw new Error('content_type');
 if(Number(request.headers.get('content-length')||0)>1024 || !request.body)throw new Error('body');
 const reader=request.body.getReader();let length=0;const chunks=[];
 while(true){const {done,value}=await reader.read();if(done)break;length+=value.length;if(length>1024){await reader.cancel();throw new Error('body')}chunks.push(value)}
 const bytes=new Uint8Array(length);let offset=0;for(const part of chunks){bytes.set(part,offset);offset+=part.length}
 return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));
}
function validRating(input) {
 return input && typeof input==='object' && !Array.isArray(input) && Object.keys(input).length===2 && Number.isInteger(input.stars) && input.stars>=1 && input.stars<=5 && Array.isArray(input.choices) && input.choices.length<=8 && input.choices.every(x=>typeof x==='string' && OPTIONS.has(x)) && new Set(input.choices).size===input.choices.length;
}
export function createRatingsHandler({verify=verifyGoogle}={}) {
 return async function ratings(request,env,which) {
  if(!['summary','me'].includes(which))return json({error:'not_found'},404);
  const methods=which==='summary'?['GET']:['GET','PUT','DELETE'];
  if(!methods.includes(request.method))return new Response(null,{status:405,headers:{...headers,Allow:methods.join(', ')}});
  if(!validConfig(env))return json({error:'not_configured'},503);
  if(which==='summary') {
   // Never publish test ratings or search markup until the operator explicitly enables display.
   if(env.RATING_PUBLIC!=='true')return json({count:0,average:null,choices:[]});
   try {
    const cache=globalThis.caches?.default;
    const key=new Request('https://cinvo.zevo.biz.id/_cache/rating-summary-v1');
    if(cache){try {const hit=await cache.match(key);if(hit)return hit}catch{}}
    const total=await env.CINVO_RATINGS_DB.prepare('SELECT COUNT(*) AS count, COALESCE(SUM(stars),0) AS total FROM cinvo_ratings').first();
    const rows=await env.CINVO_RATINGS_DB.prepare('SELECT j.value AS choice, COUNT(*) AS count FROM cinvo_ratings r, json_each(r.choices) j GROUP BY j.value').all();
    const count=Number(total?.count)||0;const sum=Number(total?.total)||0;
    const response=Response.json({count,average:count?Math.round(sum/count*10)/10:null,choices:(rows.results||[]).filter(x=>OPTIONS.has(x.choice)).map(x=>({choice:x.choice,count:Number(x.count)||0}))},{headers:{...headers,'Cache-Control':'public, max-age=60'}});
    if(cache){try {await cache.put(key,response.clone())}catch{}}
    return response;
   }catch{return json({error:'unavailable'},503)}
  }
  const auth=request.headers.get('authorization')||'';if(!/^Bearer [A-Za-z0-9._-]{1,4096}$/.test(auth))return json({error:'unauthorized'},401);
  let id;
  try {
   const token=auth.slice(7);
   if(/^[A-Za-z0-9_-]{43}$/.test(token)){const session=await readSession(request,env);if(!session)return json({error:'unauthorized'},401);id=session.accountKey}
   else {const sub=await verify(token,env.RATING_GOOGLE_WEB_CLIENT_ID);id=await accountKey(sub,env.RATING_HMAC_KEY)}
  }catch{return json({error:'unauthorized'},401)}
  const db=env.CINVO_RATINGS_DB;
  try {
   if(request.method==='GET') {
    const row=await db.prepare('SELECT stars,choices FROM cinvo_ratings WHERE account_key=?').bind(id).first();
    return json({rating:row?{stars:row.stars,choices:JSON.parse(row.choices)}:null});
   }
   if(request.method==='DELETE') {await db.prepare('DELETE FROM cinvo_ratings WHERE account_key=?').bind(id).run();return json({ok:true})}
   let data;try{data=await readBody(request)}catch{return json({error:'invalid_body'},400)}
   if(!validRating(data))return json({error:'invalid_rating'},400);
   const now=Math.floor(Date.now()/1000);
   const result=await db.prepare('INSERT INTO cinvo_ratings(account_key,stars,choices,updated_at) VALUES(?,?,?,?) ON CONFLICT(account_key) DO UPDATE SET stars=excluded.stars,choices=excluded.choices,updated_at=excluded.updated_at WHERE excluded.updated_at - cinvo_ratings.updated_at >= 10').bind(id,data.stars,JSON.stringify(data.choices),now).run();
   if(result?.meta?.changes===0){
    const existing=await db.prepare('SELECT stars,choices FROM cinvo_ratings WHERE account_key=?').bind(id).first();
    if(existing && existing.stars===data.stars && existing.choices===JSON.stringify(data.choices))return json({ok:true});
    return json({error:'rate_limited'},429);
   }
   return json({ok:true});
  }catch{return json({error:'unavailable'},503)}
 };
}
export const ratings=createRatingsHandler();
