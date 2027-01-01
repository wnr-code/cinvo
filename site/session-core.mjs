const encoder=new TextEncoder();
export function accountConfigured(env){return !!(env?.CINVO_RATINGS_DB && typeof env.RATING_HMAC_KEY==='string' && env.RATING_HMAC_KEY.length>=32 && typeof env.RATING_GOOGLE_WEB_CLIENT_ID==='string' && /^[0-9]+-[a-z0-9-]+\.apps\.googleusercontent\.com$/.test(env.RATING_GOOGLE_WEB_CLIENT_ID))}
export function readBearer(req){const raw=req.headers.get('authorization')||'';return /^Bearer [A-Za-z0-9._-]{1,4096}$/.test(raw)?raw.slice(7):null}
export async function hashSessionToken(token){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',encoder.encode(token))),v=>v.toString(16).padStart(2,'0')).join('')}
export async function readSessionToken(token,env,now=Math.floor(Date.now()/1000)){
 if(!accountConfigured(env) || !token || !/^[A-Za-z0-9_-]{43}$/.test(token))return null;
 const hash=await hashSessionToken(token);const row=await env.CINVO_RATINGS_DB.prepare('SELECT a.account_key,a.display_name,s.expires_at FROM cinvo_account_sessions s JOIN cinvo_accounts a ON a.account_key=s.account_key WHERE s.session_hash=? AND s.expires_at>?').bind(hash,now).first();
 return row?{accountKey:row.account_key,displayName:row.display_name,expiresAt:row.expires_at,sessionHash:hash}:null;
}
export async function readSession(req,env,now=Math.floor(Date.now()/1000)){return readSessionToken(readBearer(req),env,now)}
export async function readDonationSession(req,env){
 const cookies=(req.headers.get('cookie')||'').split(';').map(x=>x.trim()).filter(x=>x.startsWith('cinvo_donation_session='));
 if(cookies.length!==1)return null;
 return readSessionToken(cookies[0].slice('cinvo_donation_session='.length),env);
}
