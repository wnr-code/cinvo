import {importGoogleAvatar} from './google-avatar.mjs';
import {verifyGoogleIdentity,accountKey} from './ratings.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const json=(data,status=200)=>Response.json(data,{status,headers});
import {accountConfigured,readBearer,readSession,hashSessionToken} from './session-core.mjs';
function cleanName(s){const v=(typeof s==='string'?s:'').normalize('NFKC').replace(/[\p{Cc}\p{Cf}<>]/gu,'').replace(/\s+/g,' ').trim();return Array.from(v).slice(0,60).join('')||'Pengguna CINVO'}
export function createAccountHandler({verify=verifyGoogleIdentity,importAvatar=importGoogleAvatar}={}) {
 return async function account(req,env,ctx) {
  if(!['GET','POST','DELETE'].includes(req.method))return new Response(null,{status:405,headers:{...headers,Allow:'GET, POST, DELETE'}});
  if(!accountConfigured(env))return json({error:'not_configured'},503);
  const db=env.CINVO_RATINGS_DB;const now=Math.floor(Date.now()/1000);
  if(req.method==='POST') {
   const token=readBearer(req);if(!token)return json({error:'unauthorized'},401);
   let identity;try{identity=await verify(token,env.RATING_GOOGLE_WEB_CLIENT_ID)}catch{return json({error:'unauthorized'},401)}
   if(!identity || typeof identity.sub!=='string' || !/^[0-9]{1,255}$/.test(identity.sub))return json({error:'unauthorized'},401);
   try {
    const key=await accountKey(identity.sub,env.RATING_HMAC_KEY),name=cleanName(identity.name);
    const bytes=crypto.getRandomValues(new Uint8Array(32));const session=btoa(String.fromCharCode(...bytes)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
    const hash=await hashSessionToken(session),expires=now+30*86400;
    await db.batch([
     db.prepare('INSERT INTO cinvo_accounts(account_key,display_name,created_at,updated_at) VALUES(?,?,?,?) ON CONFLICT(account_key) DO UPDATE SET display_name=excluded.display_name,updated_at=excluded.updated_at').bind(key,name,now,now),
     db.prepare('INSERT INTO cinvo_account_sessions(session_hash,account_key,expires_at,created_at) VALUES(?,?,?,?)').bind(hash,key,expires,now)
    ]);
    if(req.headers.get('X-CINVO-Google-Avatar')==='1' && identity.picture){
     const task=Promise.resolve().then(()=>importAvatar(env,key,name,identity.picture)).catch(()=>false);
     if(ctx?.waitUntil)ctx.waitUntil(task);else await task;
    }
    return json({session,displayName:name,expiresAt:expires});
   }catch{return json({error:'unavailable'},503)}
  }
  try {
   const session=await readSession(req,env,now);if(!session)return json({error:'unauthorized'},401);
   if(req.method==='DELETE'){await db.prepare('DELETE FROM cinvo_account_sessions WHERE session_hash=?').bind(session.sessionHash).run();return json({ok:true})}
   return json({signedIn:true,displayName:session.displayName,expiresAt:session.expiresAt});
  }catch{return json({error:'unavailable'},503)}
 };
}
export const account=createAccountHandler();
