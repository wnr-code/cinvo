import {isManagedAvatarKey} from './managed-avatar-key.mjs';
import {readSession} from './session-core.mjs';
import {stripWebpMetadata} from './avatar-webp.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(x,status=200)=>Response.json(x,{status,headers});
async function limitedBody(source,max){
 if(!source.body)return null;const r=source.body.getReader(),parts=[];let n=0;
 try{for(;;){const x=await r.read();if(x.done)break;n+=x.value.length;if(n>max){await r.cancel();return null}parts.push(x.value)}const out=new Uint8Array(n);let i=0;for(const p of parts){out.set(p,i);i+=p.length}return out}catch{return null}
}
function available(env){return env?.CINVO_PROFILE_ENABLED==='true' && env?.CINVO_AVATAR_ENABLED==='true' && env?.CINVO_RATINGS_DB && env?.CINVO_AVATAR_STORE && env?.CINVO_IMAGE_PROCESSOR}
export async function avatarUpload(req,env){
 if(!available(env))return reply({error:'not_available'},503);
 if(!['POST','DELETE'].includes(req.method))return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const db=env.CINVO_RATINGS_DB,store=env.CINVO_AVATAR_STORE,now=Date.now();
  const existing=await db.prepare("SELECT upload_id,object_key,status FROM cinvo_avatar_submissions WHERE account_key=? AND status IN ('pending','removing') LIMIT 1").bind(user.accountKey).first();
  if(req.method==='DELETE'){
   if(!existing)return reply({ok:true});
   if(!isManagedAvatarKey(existing.object_key))return reply({error:'unavailable'},503);
   await db.prepare("UPDATE cinvo_avatar_submissions SET status='removing',updated_at=? WHERE upload_id=? AND account_key=? AND status='pending'").bind(now,existing.upload_id,user.accountKey).run();
   const claimed=await db.prepare("SELECT upload_id,object_key,status FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?").bind(existing.upload_id,user.accountKey).first();
   if(!claimed||claimed.status!=='removing'||!isManagedAvatarKey(claimed.object_key))return reply({error:'avatar_conflict'},409);
   await store.delete(claimed.object_key);
   await db.prepare("UPDATE cinvo_avatar_submissions SET status='removed',updated_at=? WHERE upload_id=? AND account_key=? AND status='removing'").bind(Date.now(),claimed.upload_id,user.accountKey).run();
   return reply({ok:true});
  }
  if(existing)return reply({error:'avatar_pending'},409);
  if(req.headers.get('X-CINVO-Public-Consent')!=='1'||!/^image\/jpeg(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
  const profile=await db.prepare('SELECT public_id FROM cinvo_public_profiles WHERE account_key=?').bind(user.accountKey).first();
  if(!profile)return reply({error:'profile_required'},409);
  const bucket=Math.floor(now/600000);
  const limit=await db.prepare('INSERT INTO cinvo_profile_limits(account_key,bucket,count) VALUES(?,?,1) ON CONFLICT(account_key,bucket) DO UPDATE SET count=count+1 WHERE count<15 RETURNING count').bind(user.accountKey,bucket).first();
  if(!limit)return reply({error:'rate_limited'},429);
  const input=await limitedBody(req,256*1024);if(!input||input.length<4||input[0]!==0xff||input[1]!==0xd8)return reply({error:'invalid_image'},400);
  let info,bytes;
  try {info=await env.CINVO_IMAGE_PROCESSOR.info(new Response(input).body)}
  catch{return reply({error:'image_processing_unavailable'},503)}
  if(info?.format!=='image/jpeg'||!Number.isInteger(info.width)||!Number.isInteger(info.height)||info.width<1||info.height<1||info.width>8192||info.height>8192||info.width*info.height>32000000)return reply({error:'invalid_image'},400);
  try {
   const transformed=await env.CINVO_IMAGE_PROCESSOR.input(new Response(input).body).transform({width:512,height:512,fit:'scale-down'}).output({format:'image/webp',quality:80,anim:false});
   const response=transformed.response();if(!response.ok||!/^image\/webp(?:\s*;|$)/i.test(response.headers.get('content-type')||''))throw Error('processor_error');
   const output=await limitedBody(response,512*1024);if(!output)throw Error('processor_error');
   bytes=stripWebpMetadata(output);
  }catch{return reply({error:'image_processing_unavailable'},503)}
  const id=crypto.randomUUID(),objectKey='cinvo/avatar/uploads/'+id+'.webp';
  await store.put(objectKey,bytes,{httpMetadata:{contentType:'image/webp',cacheControl:'no-store'}});
  try{
   await db.prepare("INSERT INTO cinvo_avatar_submissions(upload_id,account_key,object_key,status,created_at,updated_at) VALUES(?,?,?,'pending',?,?)").bind(id,user.accountKey,objectKey,now,now).run();
  }catch(e){
   // A lost D1 response can hide a committed insert. Delete only when a
   // successful read proves that this particular object has no submission.
   try {
    const saved=await db.prepare('SELECT upload_id FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?').bind(id,user.accountKey).first();
    if(!saved)await store.delete(objectKey);
   }catch{/* keep a private orphan if the database or R2 is unavailable */}
   const current=await db.prepare("SELECT upload_id FROM cinvo_avatar_submissions WHERE account_key=? AND status IN ('pending','removing') LIMIT 1").bind(user.accountKey).first();
   if(current)return reply({error:'avatar_pending'},409);throw e;
  }
  return reply({status:'pending',id},202);
 }catch{return reply({error:'unavailable'},503)}
}
export async function publicAvatar(req,env){
 if(!available(env))return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 const id=new URL(req.url).searchParams.get('id');
 if(!/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i.test(id||''))return reply({error:'invalid_request'},400);
 try{
  const row=await env.CINVO_RATINGS_DB.prepare("SELECT p.avatar_key FROM cinvo_public_profiles p JOIN cinvo_avatar_submissions s ON s.object_key=p.avatar_key AND s.account_key=p.account_key WHERE p.public_id=? AND s.status='approved'").bind(id).first();
  if(!row?.avatar_key||!isManagedAvatarKey(row.avatar_key))return reply({error:'not_found'},404);
  const object=await env.CINVO_AVATAR_STORE.get(row.avatar_key);if(!object?.body)return reply({error:'not_found'},404);
  return new Response(object.body,{headers:{...headers,'Content-Type':'image/webp','Content-Security-Policy':"default-src 'none'; sandbox"}});
 }catch{return reply({error:'unavailable'},503)}
}
export async function removeApprovedAvatar(req,env){
 if(!available(env))return reply({error:'not_available'},503);
 if(req.method!=='DELETE')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const db=env.CINVO_RATINGS_DB,store=env.CINVO_AVATAR_STORE;
  const pending=await db.prepare("SELECT upload_id FROM cinvo_avatar_submissions WHERE account_key=? AND status IN ('pending','removing') LIMIT 1").bind(user.accountKey).first();
  if(pending)return reply({error:'avatar_pending'},409);
  let row=await db.prepare("SELECT s.upload_id,s.object_key,s.status FROM cinvo_avatar_submissions s JOIN cinvo_public_profiles p ON p.account_key=s.account_key WHERE s.account_key=? AND ((s.status='approved' AND s.object_key=p.avatar_key) OR s.status='removing_approved') LIMIT 1").bind(user.accountKey).first();
  if(!row)return reply({ok:true});
  if(!isManagedAvatarKey(row.object_key))return reply({error:'unavailable'},503);
  if(row.status==='approved'){
   const changed=await db.prepare("UPDATE cinvo_avatar_submissions SET status='removing_approved',updated_at=? WHERE upload_id=? AND account_key=? AND status='approved'").bind(Date.now(),row.upload_id,user.accountKey).run();
   if(!changed.success)return reply({error:'avatar_conflict'},409);
  }
  row=await db.prepare("SELECT upload_id,object_key,status FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?").bind(row.upload_id,user.accountKey).first();
  if(!row||row.status!=='removing_approved'||!isManagedAvatarKey(row.object_key))return reply({error:'avatar_conflict'},409);
  await store.delete(row.object_key);
  const changed=await db.prepare("UPDATE cinvo_avatar_submissions SET status='removed',updated_at=? WHERE upload_id=? AND account_key=? AND status='removing_approved'").bind(Date.now(),row.upload_id,user.accountKey).run();
  if(!changed.success)return reply({error:'avatar_conflict'},409);
  const current=await db.prepare('SELECT status FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?').bind(row.upload_id,user.accountKey).first();
  if(current?.status!=='removed')return reply({error:'avatar_conflict'},409);
  return reply({ok:true});
 }catch{return reply({error:'unavailable'},503)}
}
export async function avatarStatus(req,env){
 if(!available(env))return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const db=env.CINVO_RATINGS_DB;
  const row=await db.prepare("SELECT status FROM cinvo_avatar_submissions WHERE account_key=? AND status IN ('pending','removing','removing_approved') ORDER BY created_at DESC LIMIT 1").bind(user.accountKey).first();
  const current=await db.prepare("SELECT EXISTS(SELECT 1 FROM cinvo_avatar_submissions s WHERE s.account_key=p.account_key AND s.object_key=p.avatar_key AND s.status='approved') AS available FROM cinvo_public_profiles p WHERE p.account_key=?").bind(user.accountKey).first();
  return reply({pending:row?.status||null,hasAvatar:current?.available===1});
 }catch{return reply({error:'unavailable'},503)}
}
