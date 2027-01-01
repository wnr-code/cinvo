import {monthWindow} from './donation-ranking.mjs';
import {donorTier} from './profile-badges.mjs';
import {readSession} from './session-core.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(body,status=200)=>Response.json(body,{status,headers});
async function jsonLimited(req){if(!req.body)return null;const r=req.body.getReader(),parts=[];let n=0;try{for(;;){const x=await r.read();if(x.done)break;n+=x.value.length;if(n>2048){await r.cancel();return null}parts.push(x.value)}const bytes=new Uint8Array(n);let i=0;for(const p of parts){bytes.set(p,i);i+=p.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes))}catch{return null}}
const covers=new Set(['aurora','ocean','sunset']);
function cleanName(value){if(typeof value!=='string')return null;const s=value.normalize('NFKC').replace(/[\p{Cc}\p{Cf}<>]/gu,'').replace(/\s+/g,' ').trim();return s&&Array.from(s).length<=60?s:null}
export async function profile(req,env){
 if(env?.CINVO_PROFILE_ENABLED!=='true'||!env?.CINVO_RATINGS_DB)return reply({error:'not_available'},503);
 if(!['GET','PUT'].includes(req.method))return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const db=env.CINVO_RATINGS_DB,now=Date.now();
  let row;
  if(req.method==='PUT'){
   if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
   const body=await jsonLimited(req);
   if(!body||typeof body!=='object'||Array.isArray(body)||Object.keys(body).some(k=>!['displayName','coverId'].includes(k))||!covers.has(body.coverId))return reply({error:'invalid_request'},400);
   const name=cleanName(body.displayName);if(!name)return reply({error:'invalid_request'},400);
   row=await db.prepare('SELECT public_id,display_name,cover_id FROM cinvo_public_profiles WHERE account_key=?').bind(user.accountKey).first();
   if(!row||row.display_name!==name||row.cover_id!==body.coverId){
    const bucket=Math.floor(now/600000);
    const limit=await db.prepare('INSERT INTO cinvo_profile_limits(account_key,bucket,count) VALUES(?,?,1) ON CONFLICT(account_key,bucket) DO UPDATE SET count=count+1 WHERE count<15 RETURNING count').bind(user.accountKey,bucket).first();
    if(!limit)return reply({error:'rate_limited'},429);
    row=await db.prepare('INSERT INTO cinvo_public_profiles(account_key,public_id,display_name,cover_id,created_at,updated_at) VALUES(?,?,?,?,?,?) ON CONFLICT(account_key) DO UPDATE SET display_name=excluded.display_name,cover_id=excluded.cover_id,updated_at=excluded.updated_at RETURNING public_id,display_name,cover_id').bind(user.accountKey,crypto.randomUUID(),name,body.coverId,now,now).first();
    if(!row)throw Error('profile_write_failed');
   }
  }else row=await db.prepare('SELECT public_id,display_name,cover_id FROM cinvo_public_profiles WHERE account_key=?').bind(user.accountKey).first();
  const avatarUploadAvailable=env.CINVO_AVATAR_ENABLED==='true'&&!!env.CINVO_AVATAR_STORE&&!!env.CINVO_IMAGE_PROCESSOR;
  return reply({profile:row?{publicId:row.public_id,displayName:row.display_name,coverId:row.cover_id}:{publicId:null,displayName:user.displayName,coverId:'aurora'},avatarUploadAvailable});
 }catch{return reply({error:'unavailable'},503)}
}
// Profile id is a public random UUID, never the account key or session token.
export async function publicProfile(req,env){
 if(env?.CINVO_PROFILE_ENABLED!=='true'||!env?.CINVO_RATINGS_DB)return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 const id=new URL(req.url).searchParams.get('id');
 if(!/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i.test(id||''))return reply({error:'invalid_request'},400);
 try {
  const row=await env.CINVO_RATINGS_DB.prepare('SELECT public_id,display_name,cover_id FROM cinvo_public_profiles WHERE public_id=?').bind(id).first();
  if(!row)return reply({error:'not_found'},404);
  const result={publicId:row.public_id,displayName:row.display_name,coverId:row.cover_id};
  if(env.CINVO_AVATAR_ENABLED==='true'&&env.CINVO_AVATAR_STORE&&env.CINVO_IMAGE_PROCESSOR){
   const avatar=await env.CINVO_RATINGS_DB.prepare("SELECT EXISTS(SELECT 1 FROM cinvo_avatar_submissions s WHERE s.account_key=p.account_key AND s.object_key=p.avatar_key AND s.status='approved') AS available FROM cinvo_public_profiles p WHERE p.public_id=?").bind(id).first();
   result.hasAvatar=avatar?.available===1;
  }
  if(env.CINVO_COIN_ENABLED==='true'){
   const {from,to,label}=monthWindow();
   const badges=await env.CINVO_RATINGS_DB.prepare("SELECT EXISTS(SELECT 1 FROM cinvo_coin_ledger l WHERE l.account_key=p.account_key AND l.kind='topup' AND l.delta>0) AS coin_crown,COALESCE((SELECT SUM(d.amount) FROM cinvo_donation_rank_claims c JOIN donation_attempts d ON d.attempt_id=c.attempt_id WHERE c.account_key=p.account_key AND c.paid_at>=? AND c.paid_at<? AND d.status='PAID'),0) AS donation_total FROM cinvo_public_profiles p WHERE p.public_id=?").bind(from,to,id).first();
   const total=Number(badges?.donation_total||0);if(!Number.isSafeInteger(total)||total<0)throw Error('invalid_donation_total');
   result.coinCrown=badges?.coin_crown===1;result.donation={tier:donorTier(total),month:label,timezone:'Asia/Jakarta'};
  }
  return reply({profile:result});
 }catch{return reply({error:'unavailable'},503)}
}
