import {isManagedAvatarKey} from './managed-avatar-key.mjs';
import {safeToken} from './coin-moderation.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(body,status=200)=>Response.json(body,{status,headers});
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
async function bodyLimited(req){if(!req.body)return null;const r=req.body.getReader(),chunks=[];let n=0;try{for(;;){const x=await r.read();if(x.done)break;n+=x.value.length;if(n>1024){await r.cancel();return null}chunks.push(x.value)}let b=new Uint8Array(n),i=0;for(const c of chunks){b.set(c,i);i+=c.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(b))}catch{return null}}
async function authorised(req,env){const secret=env?.CINVO_MODERATION_TOKEN,auth=req.headers.get('authorization')||'';return typeof secret==='string'&&secret.length>=32&&auth.startsWith('Bearer ')&&auth.length<=520&&await safeToken(auth.slice(7),secret)}
function ready(env){return env?.CINVO_AVATAR_ENABLED==='true'&&env?.CINVO_PROFILE_ENABLED==='true'&&env?.CINVO_RATINGS_DB&&env?.CINVO_AVATAR_STORE}
export async function avatarModeration(req,env,preview=false){
 if(!ready(env)||typeof env.CINVO_MODERATION_TOKEN!=='string'||env.CINVO_MODERATION_TOKEN.length<32)return reply({error:'not_available'},503);
 if(!await authorised(req,env))return reply({error:'unauthorized'},401);
 if(preview && req.method!=='GET')return reply({error:'method_not_allowed'},405);
 if(!preview&&!['GET','POST'].includes(req.method))return reply({error:'method_not_allowed'},405);
 try{
  const db=env.CINVO_RATINGS_DB,store=env.CINVO_AVATAR_STORE;
  if(preview){
   const id=new URL(req.url).searchParams.get('id');if(!uuid.test(id||''))return reply({error:'invalid_request'},400);
   const row=await db.prepare("SELECT object_key FROM cinvo_avatar_submissions WHERE upload_id=? AND status='pending'").bind(id).first();if(!row||!isManagedAvatarKey(row.object_key))return reply({error:'not_found'},404);
   const object=await store.get(row.object_key);if(!object?.body)return reply({error:'not_found'},404);
   return new Response(object.body,{headers:{...headers,'Content-Type':'image/webp','Content-Security-Policy':"default-src 'none'; sandbox"}});
  }
  if(req.method==='GET'){
   const result=await db.prepare("SELECT s.upload_id,s.created_at,p.display_name FROM cinvo_avatar_submissions s JOIN cinvo_public_profiles p ON p.account_key=s.account_key WHERE s.status='pending' ORDER BY s.created_at,s.upload_id LIMIT 50").all();
   return reply({avatars:(result.results||[]).map(x=>({id:x.upload_id,displayName:x.display_name,createdAt:x.created_at}))});
  }
  if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
  const v=await bodyLimited(req);if(!v||typeof v!=='object'||Array.isArray(v)||Object.keys(v).some(k=>!['id','action'].includes(k))||!uuid.test(v.id||'')||!['approve','reject'].includes(v.action))return reply({error:'invalid_request'},400);
  const row=await db.prepare('SELECT upload_id,object_key,status FROM cinvo_avatar_submissions WHERE upload_id=?').bind(v.id).first();
  if(!row)return reply({error:'not_found'},404);
  if(!isManagedAvatarKey(row.object_key))return reply({error:'unavailable'},503);
  const target=v.action==='approve'?'approved':'rejected';if(row.status===target)return reply({id:v.id,status:target});
  if(v.action==='approve'){
   if(row.status!=='pending')return reply({error:'invalid_transition'},409);
   const changed=await db.prepare("UPDATE cinvo_avatar_submissions SET status='approved',updated_at=? WHERE upload_id=? AND status='pending'").bind(Date.now(),v.id).run();
   if(!changed.success)return reply({error:'avatar_conflict'},409);
   // D1 may include the profile-update and audit triggers in meta.changes.
   const current=await db.prepare('SELECT status FROM cinvo_avatar_submissions WHERE upload_id=?').bind(v.id).first();
   if(current?.status!=='approved')return reply({error:'avatar_conflict'},409);
   return reply({id:v.id,status:'approved'});
  }
  if(!['pending','removing'].includes(row.status))return reply({error:'invalid_transition'},409);
  if(row.status==='pending')await db.prepare("UPDATE cinvo_avatar_submissions SET status='removing',updated_at=? WHERE upload_id=? AND status='pending'").bind(Date.now(),v.id).run();
  const claimed=await db.prepare('SELECT object_key,status FROM cinvo_avatar_submissions WHERE upload_id=?').bind(v.id).first();
  if(!claimed||claimed.status!=='removing'||!isManagedAvatarKey(claimed.object_key))return reply({error:'avatar_conflict'},409);
  await store.delete(claimed.object_key);
  const changed=await db.prepare("UPDATE cinvo_avatar_submissions SET status='rejected',updated_at=? WHERE upload_id=? AND status='removing'").bind(Date.now(),v.id).run();
  if(!changed.success)return reply({error:'avatar_conflict'},409);
  const current=await db.prepare('SELECT status FROM cinvo_avatar_submissions WHERE upload_id=?').bind(v.id).first();
  if(current?.status!=='rejected')return reply({error:'avatar_conflict'},409);
  return reply({id:v.id,status:'rejected'});
 }catch{return reply({error:'unavailable'},503)}
}
