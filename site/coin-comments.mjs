import {monthWindow} from './donation-ranking.mjs';
import {donorTier} from './profile-badges.mjs';
import {takeCoinLimit} from './coin-limits.mjs';
import {readSession} from './session-core.mjs';

const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const reply=(body,status=200)=>Response.json(body,{status,headers});
const providers=new Set(['moboreels','wetv','reelshort','shortmax','netshort','flickreels','sereal']);
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const validTitle=x=>typeof x==='string' && x.length>=1 && x.length<=256 && !/[\u0000-\u001f\u007f]/.test(x);
async function limitedJson(req){
 if(!req.body)return null;const r=req.body.getReader();let n=0,chunks=[];
 try {for(;;){const x=await r.read();if(x.done)break;n+=x.value.length;if(n>4096){await r.cancel();return null}chunks.push(x.value)}const bytes=new Uint8Array(n);let i=0;for(const x of chunks){bytes.set(x,i);i+=x.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes))}catch{return null}
}
function identical(row,account,comment){return row && row.account_key===account && row.provider===comment.provider && row.title_key===comment.titleKey && row.body===comment.body}

// Routed but disabled by default until payment, moderation and migration are ready.
export async function coinComments(req,env) {
 if(env?.CINVO_COIN_ENABLED!=='true'||env?.CINVO_DISCUSSION_ENABLED!=='true')return reply({error:'not_available'},503);
 if(!['GET','POST'].includes(req.method))return reply({error:'method_not_allowed'},405);
 if(!env.CINVO_RATINGS_DB)return reply({error:'not_configured'},503);
 try {
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const db=env.CINVO_RATINGS_DB;
  if(req.method==='GET'){
   const url=new URL(req.url),provider=url.searchParams.get('provider'),title=url.searchParams.get('title');
   if((provider===null)!==(title===null) || (provider!==null&&(!providers.has(provider)||!validTitle(title))))return reply({error:'invalid_request'},400);
   const profileOn=env.CINVO_PROFILE_ENABLED==='true';
   const {from,to}=monthWindow();
   const base=profileOn
    ? "SELECT c.comment_key,c.provider,c.title_key,c.body,c.created_at,COALESCE(p.display_name,a.display_name) AS display_name,p.public_id,p.cover_id,EXISTS(SELECT 1 FROM cinvo_coin_ledger l WHERE l.account_key=c.account_key AND l.kind='topup' AND l.delta>0) AS coin_crown,COALESCE((SELECT SUM(d.amount) FROM cinvo_donation_rank_claims rc JOIN donation_attempts d ON d.attempt_id=rc.attempt_id WHERE rc.account_key=c.account_key AND rc.paid_at>=? AND rc.paid_at<? AND d.status='PAID'),0) AS donation_total FROM cinvo_comments c JOIN cinvo_accounts a ON a.account_key=c.account_key LEFT JOIN cinvo_public_profiles p ON p.account_key=c.account_key WHERE c.status='visible'"
    : "SELECT c.comment_key,c.provider,c.title_key,c.body,c.created_at,a.display_name FROM cinvo_comments c JOIN cinvo_accounts a ON a.account_key=c.account_key WHERE c.status='visible'";
   const sql=base+(provider===null?'':' AND c.provider=? AND c.title_key=?')+' ORDER BY c.created_at DESC,c.comment_key DESC LIMIT 50';
   const args=[...(profileOn?[from,to]:[]),...(provider===null?[]:[provider,title])];
   const stmt=db.prepare(sql);const rows=await (args.length?stmt.bind(...args):stmt).all();
   const comments=(rows.results||[]).map(r=>({id:r.comment_key,provider:r.provider,titleKey:r.title_key,body:r.body,createdAt:r.created_at,displayName:r.display_name,...(profileOn?{publicProfileId:r.public_id??null,coverId:r.cover_id??'aurora',coinCrown:r.coin_crown===1,donationTier:donorTier(Number(r.donation_total||0))}:{})}));
   return reply({comments});
  }
  if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
  const v=await limitedJson(req);
  if(!v || typeof v!=='object' || Array.isArray(v) || Object.keys(v).some(k=>!['id','provider','titleKey','body'].includes(k)) || !uuid.test(v.id||'') || !providers.has(v.provider) || !validTitle(v.titleKey) || typeof v.body!=='string' || v.body!==v.body.trim() || !v.body || Array.from(v.body).length>500 || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/.test(v.body))return reply({error:'invalid_request'},400);
  const find=()=>db.prepare('SELECT account_key,provider,title_key,body,status FROM cinvo_comments WHERE comment_key=?').bind(v.id).first();
  const existing=await find();
  if(existing)return identical(existing,user.accountKey,v)?reply({id:v.id,status:existing.status}):reply({error:'attempt_conflict'},409);
  const now=Date.now();
  if(!await takeCoinLimit(db,user.accountKey,'comment',20,now))return reply({error:'rate_limited'},429);
  try {
   await db.prepare("INSERT INTO cinvo_comments(comment_key,account_key,provider,title_key,body,status,created_at,updated_at) VALUES(?,?,?,?,?,'pending',?,?)").bind(v.id,user.accountKey,v.provider,v.titleKey,v.body,now,now).run();
  }catch(err){
   // A concurrent retry may have committed; compare the full intent and owner.
   const prior=await find();if(prior)return identical(prior,user.accountKey,v)?reply({id:v.id,status:prior.status}):reply({error:'attempt_conflict'},409);
   if(String(err?.message||'').includes('insufficient_coins'))return reply({error:'insufficient_coins'},402);
   throw err;
  }
  return reply({id:v.id,status:'pending'},201);
 }catch{return reply({error:'unavailable'},503)}
}
