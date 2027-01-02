import {readSession} from './session-core.mjs';
import {coinModeration} from './coin-moderation.mjs';
import {avatarModeration} from './avatar-moderation.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(body,status=200)=>Response.json(body,{status,headers});

const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
async function actionDetails(req,resource){
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return null;
 const reader=req.clone().body?.getReader();if(!reader)return null;
 try {
  const chunks=[];let size=0;
  for(;;){const part=await reader.read();if(part.done)break;size+=part.value.length;if(size>1024){await reader.cancel();return null}chunks.push(part.value)}
  const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.length}
  const value=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));
  if(!value||typeof value!=='object'||Array.isArray(value)||Object.keys(value).some(k=>!['id','action'].includes(k))||!uuid.test(value.id||''))return null;
  const actions=resource==='comments'?['visible','hidden']:['approve','reject'];
  return actions.includes(value.action)?{id:value.id,action:value.action}:null;
 }catch{return null}
}

// The shared admin secret never leaves this Worker. Every request is checked
// against a verified CINVO session and a revocable server-side moderator role.
export function createModeratorHandler({session=readSession,comments=coinModeration,avatars=avatarModeration}={}) {
 return async function moderator(req,env,resource) {
  if(env?.CINVO_MODERATOR_ENABLED!=='true'||!env?.CINVO_RATINGS_DB)return reply({error:'not_available'},503);
  if(!['status','comments','avatars','avatar-preview'].includes(resource))return reply({error:'not_found'},404);
  if(resource==='status' && req.method!=='GET')return reply({error:'method_not_allowed'},405);
  try {
   const user=await session(req,env);if(!user)return reply({error:'unauthorized'},401);
   const role=await env.CINVO_RATINGS_DB.prepare('SELECT enabled FROM cinvo_moderators WHERE account_key=?').bind(user.accountKey).first();
   if(role?.enabled!==1)return reply({error:'forbidden'},403);
   if(resource==='status')return reply({moderator:true});
   if(!['GET','POST'].includes(req.method)||(resource==='avatar-preview' && req.method!=='GET'))return reply({error:'method_not_allowed'},405);
   if(typeof env.CINVO_MODERATION_TOKEN!=='string'||env.CINVO_MODERATION_TOKEN.length<32)return reply({error:'not_available'},503);
   // Record the authenticated actor and intended operation before any mutation.
   // This is a request audit, not a claim that the subsequent action succeeded.
   if(req.method==='POST') {
    const details=await actionDetails(req,resource);if(!details)return reply({error:'invalid_request'},400);
    const logged=await env.CINVO_RATINGS_DB.prepare('INSERT INTO cinvo_moderator_requests(id,account_key,operation,target_id,action,created_at) VALUES(?,?,?,?,?,?)').bind(crypto.randomUUID(),user.accountKey,resource==='comments'?'comments':'avatars',details.id,details.action,Date.now()).run();
    if(!logged.success)return reply({error:'unavailable'},503);
   }
   const h=new Headers(req.headers);h.set('Authorization','Bearer '+env.CINVO_MODERATION_TOKEN);
   const internal=new Request(req,{headers:h});
   return resource==='comments'?comments(internal,env):avatars(internal,env,resource==='avatar-preview');
  }catch{return reply({error:'unavailable'},503)}
 };
}
export const moderatorAccess=createModeratorHandler();
