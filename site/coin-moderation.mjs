const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(body,status=200)=>Response.json(body,{status,headers});
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
export async function safeToken(received,expected){
 const enc=new TextEncoder();
 const [a,b]=await Promise.all([crypto.subtle.digest('SHA-256',enc.encode(received)),crypto.subtle.digest('SHA-256',enc.encode(expected))]);
 const x=new Uint8Array(a),y=new Uint8Array(b);let diff=0;for(let i=0;i<x.length;i++)diff|=x[i]^y[i];return diff===0;
}
async function bodyLimited(req){
 if(!req.body)return null;const reader=req.body.getReader(),parts=[];let n=0;
 try{for(;;){const x=await reader.read();if(x.done)break;n+=x.value.length;if(n>1024){await reader.cancel();return null}parts.push(x.value)}let bytes=new Uint8Array(n),offset=0;for(const part of parts){bytes.set(part,offset);offset+=part.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes))}catch{return null}
}
// Dedicated backend-only token: never put this token in the APK, logs or URL.
export async function coinModeration(req,env){
 if(env?.CINVO_COIN_ENABLED!=='true'||!env?.CINVO_RATINGS_DB||typeof env.CINVO_MODERATION_TOKEN!=='string'||env.CINVO_MODERATION_TOKEN.length<32)return reply({error:'not_available'},503);
 if(!['GET','POST'].includes(req.method))return reply({error:'method_not_allowed'},405);
 const auth=req.headers.get('authorization')||'';
 if(!auth.startsWith('Bearer ')||auth.length>520||!await safeToken(auth.slice(7),env.CINVO_MODERATION_TOKEN))return reply({error:'unauthorized'},401);
 try{
  const db=env.CINVO_RATINGS_DB;
  if(req.method==='GET'){
   const status=new URL(req.url).searchParams.get('status')||'pending';
   if(!['pending','visible'].includes(status))return reply({error:'invalid_request'},400);
   const order=status==='visible'?'DESC':'ASC';
   const result=await db.prepare(`SELECT c.comment_key,c.provider,c.title_key,c.body,c.status,c.created_at,a.display_name FROM cinvo_comments c JOIN cinvo_accounts a ON a.account_key=c.account_key WHERE c.status=? ORDER BY c.created_at ${order},c.comment_key ${order} LIMIT 50`).bind(status).all();
   return reply({comments:(result.results||[]).map(c=>({id:c.comment_key,provider:c.provider,titleKey:c.title_key,body:c.body,status:c.status,createdAt:c.created_at,displayName:c.display_name}))});
  }
  if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
  const v=await bodyLimited(req);
  if(!v||typeof v!=='object'||Array.isArray(v)||Object.keys(v).some(k=>!['id','action'].includes(k))||!uuid.test(v.id||'')||!['visible','hidden'].includes(v.action))return reply({error:'invalid_request'},400);
  const now=Date.now(),actionId=crypto.randomUUID();
  const out=await db.batch([
   db.prepare("INSERT INTO cinvo_comment_moderation(id,comment_key,old_status,new_status,created_at) SELECT ?,comment_key,status,?,? FROM cinvo_comments WHERE comment_key=? AND status IN ('pending','visible','hidden') AND status<>?").bind(actionId,v.action,now,v.id,v.action),
   db.prepare("UPDATE cinvo_comments SET status=?,updated_at=? WHERE comment_key=? AND status IN ('pending','visible','hidden') AND status<>?").bind(v.action,now,v.id,v.action)
  ]);
  if(!out.every(x=>x.success))return reply({error:'unavailable'},503);
  // D1 meta.changes may include the refund trigger's ledger insert. Read the
  // committed state instead of assuming an update can only report one change.
  const row=await db.prepare('SELECT status FROM cinvo_comments WHERE comment_key=?').bind(v.id).first();
  if(!row)return reply({error:'not_found'},404);
  if(row.status===v.action)return reply({id:v.id,status:row.status});
  return reply({error:'invalid_transition'},409);
 }catch(e){if(String(e?.message||'').includes('refunded_comment'))return reply({error:'refunded_comment'},409);return reply({error:'unavailable'},503)}
}
