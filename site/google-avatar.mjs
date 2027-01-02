import {stripWebpMetadata} from './avatar-webp.mjs';

// The URL must come from a verified Google ID token, never a client parameter.
export function trustedGooglePicture(value){
 if(typeof value!=='string'||value.length>2048)return null;
 try {const u=new URL(value);if(u.protocol!=='https:'||u.username||u.password||u.port||!/^lh[3-6]\.googleusercontent\.com$/i.test(u.hostname)||u.hash)return null;return u.href}catch{return null}
}
async function limited(response,max){
 if(!response.body)return null;const r=response.body.getReader(),parts=[];let size=0;
 try{for(;;){const p=await r.read();if(p.done)break;size+=p.value.length;if(size>max){r.cancel().catch(()=>{});return null}parts.push(p.value)}const b=new Uint8Array(size);let i=0;for(const p of parts){b.set(p,i);i+=p.length}return b}catch{return null}
}
// Best effort: never make sign-in depend on Google image availability. Do not
// replace a chosen photo or re-create a photo a user explicitly removed.
export async function importGoogleAvatar(env,accountKey,displayName,picture,fetcher=fetch){
 const url=trustedGooglePicture(picture);
 if(!url||env?.CINVO_GOOGLE_AVATAR_ENABLED!=='true'||env?.CINVO_PROFILE_ENABLED!=='true'||env?.CINVO_AVATAR_ENABLED!=='true'||!env?.CINVO_RATINGS_DB||!env?.CINVO_AVATAR_STORE||!env?.CINVO_IMAGE_PROCESSOR)return false;
 const db=env.CINVO_RATINGS_DB,store=env.CINVO_AVATAR_STORE;
 const old=await db.prepare('SELECT EXISTS(SELECT 1 FROM cinvo_avatar_submissions WHERE account_key=?) AS present, (SELECT avatar_key FROM cinvo_public_profiles WHERE account_key=?) AS avatar_key').bind(accountKey,accountKey).first();
 if(old?.present===1||old?.avatar_key)return false;
 const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),5000);
 let input;try{const r=await fetcher(url,{method:'GET',redirect:'manual',signal:controller.signal,headers:{Accept:'image/jpeg, image/png, image/webp'}});if(!r.ok||r.status!==200||!/^image\/(jpeg|png|webp)(?:\s*;|$)/i.test(r.headers.get('content-type')||''))return false;input=await limited(r,1024*1024)}finally{clearTimeout(timeout)}
 if(!input||input.length<4)return false;
 const processor=env.CINVO_IMAGE_PROCESSOR,info=await processor.info(new Response(input).body);
 if(!['image/jpeg','image/png','image/webp'].includes(info?.format)||!Number.isInteger(info.width)||!Number.isInteger(info.height)||info.width<1||info.height<1||info.width>8192||info.height>8192||info.width*info.height>32000000)return false;
 const transformed=await processor.input(new Response(input).body).transform({width:512,height:512,fit:'scale-down'}).output({format:'image/webp',quality:80,anim:false});const out=transformed.response();
 if(!out.ok||!/^image\/webp(?:\s*;|$)/i.test(out.headers.get('content-type')||''))return false;
 const output=await limited(out,512*1024);if(!output)return false;const bytes=stripWebpMetadata(output);
 const id=crypto.randomUUID(),objectKey='cinvo/avatar/google/'+id+'.webp',now=Date.now();
 await store.put(objectKey,bytes,{httpMetadata:{contentType:'image/webp',cacheControl:'no-store'}});
 try {
  await db.batch([
   db.prepare("INSERT INTO cinvo_public_profiles(account_key,public_id,display_name,cover_id,created_at,updated_at) VALUES(?,?,?,'aurora',?,?) ON CONFLICT(account_key) DO NOTHING").bind(accountKey,crypto.randomUUID(),displayName,now,now),
   db.prepare("INSERT INTO cinvo_avatar_submissions(upload_id,account_key,object_key,status,created_at,updated_at) SELECT ?,?,?,'pending',?,? WHERE EXISTS(SELECT 1 FROM cinvo_public_profiles WHERE account_key=? AND avatar_key IS NULL) AND NOT EXISTS(SELECT 1 FROM cinvo_avatar_submissions WHERE account_key=?)").bind(id,accountKey,objectKey,now,now,accountKey,accountKey),
   db.prepare("UPDATE cinvo_avatar_submissions SET status='approved',updated_at=? WHERE upload_id=? AND account_key=? AND status='pending'").bind(now,id,accountKey),
   db.prepare("INSERT INTO cinvo_google_avatar_imports(upload_id,account_key,created_at) SELECT upload_id,account_key,? FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=? AND status='approved'").bind(now,id,accountKey)
  ]);
  const saved=await db.prepare("SELECT status FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?").bind(id,accountKey).first();
  if(saved?.status==='approved')return true;
  await store.delete(objectKey);return false;
 }catch(e){
  // A D1 batch may have committed even if its response was lost. Never delete
  // an object that might already be referenced by an approved public profile.
  try{const row=await db.prepare('SELECT upload_id FROM cinvo_avatar_submissions WHERE upload_id=? AND account_key=?').bind(id,accountKey).first();if(!row)await store.delete(objectKey)}catch{/* leave private orphan for later cleanup */}
  throw e;
 }
}
