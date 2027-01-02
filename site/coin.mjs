import {takeCoinLimit} from './coin-limits.mjs';
import {readSession} from './session-core.mjs';
const packs=Object.freeze({test:{amount:2000,coins:10},mini:{amount:10000,coins:50},basic:{amount:20000,coins:100},plus:{amount:50000,coins:250}});
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const payId=/^pay_[A-Za-z0-9_-]{3,100}$/;
const orderId=/^ord_[A-Za-z0-9_-]{3,100}$/;
const reply=(x,status=200)=>Response.json(x,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
async function readJson(req,max=4096){if(!req.body)return null;const r=req.body.getReader(),chunks=[];let n=0;try{for(;;){const x=await r.read();if(x.done)break;n+=x.value.length;if(n>max){await r.cancel();return null}chunks.push(x.value)}const b=new Uint8Array(n);let i=0;for(const c of chunks){b.set(c,i);i+=c.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(b))}catch{return null}}
async function upstream(url,init,fetcher){const r=await fetcher(url,{...init,redirect:'manual',signal:AbortSignal.timeout(12000)});return {response:r,body:await readJson(r,131072)}}
function checkoutValid(s){try{const u=new URL(s);return u.origin==='https://pay.zevo.biz.id'&&!u.username&&!u.password&&!u.hash&&/^\/checkout\/[A-Za-z0-9_-]{16,256}$/.test(u.pathname)}catch{return false}}
const enabled=env=>env?.CINVO_COIN_ENABLED==='true' && env?.CINVO_RATINGS_DB;
const readable=env=>(env?.CINVO_COIN_ENABLED==='true'||env?.CINVO_WALLET_READ_ENABLED==='true')&&env?.CINVO_RATINGS_DB;
// Public sales require their own opt-in flag. The discounted test package is
// permanently restricted to the explicitly configured beta account.
const isBetaBuyer=(env,user)=>env?.CINVO_COIN_BETA_MODE==='true'&&typeof env.CINVO_COIN_BETA_ACCOUNT==='string'&&env.CINVO_COIN_BETA_ACCOUNT.length>0&&env.CINVO_COIN_BETA_ACCOUNT===user.accountKey;
const allowedBuyer=(env,user,pack)=>isBetaBuyer(env,user)||(env?.CINVO_COIN_PUBLIC_SALES_ENABLED==='true'&&pack!=='test');
export async function coinAccount(req,env){
 if(!readable(env))return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const row=await env.CINVO_RATINGS_DB.prepare("SELECT COALESCE(SUM(delta),0) AS balance, COALESCE(MAX(CASE WHEN kind='topup' AND delta>0 THEN 1 ELSE 0 END),0) AS coin_crown FROM cinvo_coin_ledger WHERE account_key=?").bind(user.accountKey).first();
  return reply({balance:row?.balance??0,coinCrown:row?.coin_crown===1,commentCost:10,checkoutChangeAvailable:env.CINVO_CHECKOUT_CHANGE_ENABLED==='true',salesAvailable:env.CINVO_COIN_ENABLED==='true'&&allowedBuyer(env,user,'mini'),packages:Object.entries(packs).filter(([id])=>id!=='test'||isBetaBuyer(env,user)).map(([id,v])=>({id,...v}))});
 }catch{return reply({error:'unavailable'},503)}
}
export async function createCoinOrder(req,env,fetcher=fetch){
 if(!enabled(env)||!env.CGS_APP_API_KEY)return reply({error:'not_available'},503);
 if(req.method!=='POST')return reply({error:'method_not_allowed'},405);
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const v=await readJson(req);if(!v||typeof v!=='object'||Array.isArray(v)||Object.keys(v).some(k=>!['id','package'].includes(k))||!uuid.test(v.id||'')||!Object.hasOwn(packs,v.package))return reply({error:'invalid_request'},400);
  if(!allowedBuyer(env,user,v.package))return reply({error:'not_available'},503);
  const p=packs[v.package],db=env.CINVO_RATINGS_DB,now=Date.now();
  let row=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(v.id).first();
  const matches=r=>r.account_key===user.accountKey&&r.package_code===v.package&&r.amount===p.amount&&r.coins===p.coins;
  if(row&&!matches(row))return reply({error:'attempt_conflict'},409);
  if(row?.status==='PAID')return reply({status:'PAID',coins:p.coins});
  if(row&&(!['CREATING','PENDING'].includes(row.status)||now-row.created_at>47*3600000))return reply({error:'attempt_expired'},409);
  if(!await takeCoinLimit(db,user.accountKey,'coin_order',8,now))return reply({error:'rate_limited'},429);
  await db.prepare("INSERT OR IGNORE INTO cinvo_coin_orders(order_key,account_key,package_code,amount,coins,status,created_at,updated_at) VALUES(?,?,?,?,?,'CREATING',?,?)").bind(v.id,user.accountKey,v.package,p.amount,p.coins,now,now).run();
  row=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(v.id).first();
  if(!row||!matches(row))return reply({error:'attempt_conflict'},409);
  if(row.status==='PAID')return reply({status:'PAID',coins:p.coins});
  if(!['CREATING','PENDING'].includes(row.status)||now-row.created_at>47*3600000)return reply({error:'attempt_expired'},409);
  const payload={amount:p.amount,currency:'IDR',payment_method:'midtrans-qris',external_reference:'coin-'+v.id,description:'Isi Coin CINVO',return_url:'https://cinvo.zevo.biz.id/'};
  const {response,body}=await upstream('https://pay.zevo.biz.id/api/v1/payments/create',{method:'POST',headers:{Authorization:'Bearer '+(env.CGS_APP_API_KEY_NEXT||env.CGS_APP_API_KEY),'Idempotency-Key':'cinvo-coin-'+v.id,'Content-Type':'application/json'},body:JSON.stringify(payload)},fetcher);
  if(!response.ok){if(body?.error?.code==='amount_requires_rounding')return reply({error:'amount_requires_rounding'},409);return reply({error:'payment_unavailable'},503)}
  if(!body||!payId.test(body.payment_id||'')||!orderId.test(body.order_id||'')||body.amount!==p.amount||body.requested_amount!==p.amount||body.currency!=='IDR'||!checkoutValid(body.checkout_url))return reply({error:'invalid_provider_response'},502);
  const result=await db.prepare("UPDATE cinvo_coin_orders SET payment_id=COALESCE(payment_id,?),provider_order_id=COALESCE(provider_order_id,?),status=CASE WHEN status='PAID' THEN 'PAID' ELSE 'PENDING' END,updated_at=? WHERE order_key=? AND (payment_id IS NULL OR payment_id=?) AND (provider_order_id IS NULL OR provider_order_id=?)").bind(body.payment_id,body.order_id,Date.now(),v.id,body.payment_id,body.order_id).run();
  if(!result.success||result.meta?.changes!==1)return reply({error:'storage_unavailable'},503);
  const current=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(v.id).first();
  if(current?.status==='PAID')return reply({status:'PAID',coins:p.coins});
  if(response.status===202||body.provider_checkout_ready===false)return reply({status:'CREATING'},202);
  const qr=body.payment_instructions?.qr_string;
  if(typeof qr!=='string'||qr.length<20||qr.length>2000||!/^000201[\x20-\x7e]+$/.test(qr))return reply({status:'CREATING'},202);
  const expiry=typeof body.expires_at==='string' && Number.isFinite(Date.parse(body.expires_at))?body.expires_at:null;
  const total=body.payment_instructions?.qr_amount;
  return reply({status:'PENDING',amount:p.amount,coins:p.coins,qrString:qr,...(expiry?{expiresAt:expiry}:{}),...(Number.isSafeInteger(total)&&total>=p.amount?{qrAmount:total}:{})});
 }catch{return reply({error:'payment_unavailable'},503)}
}
// Internal settlement. Called only after a verified webhook or an
// authenticated Zevo status lookup has validated the payment identity.
// null means this is not a Coin order; false means retry/fail closed.
export async function processCoinPaid(event,env){
 const d=event?.data,ref=d?.external_reference;
 if(typeof ref!=='string'||!ref.startsWith('coin-'))return null;
 // Settlement must remain available for already-created orders even when new
 // purchases are paused. Only verified server-side sources may call this.
 if(!env?.CINVO_RATINGS_DB)return false;
 const key=ref.slice(5);
 if(!uuid.test(key)||!payId.test(d?.payment_id||'')||!orderId.test(d?.order_id||'')||!Number.isSafeInteger(d?.amount)||d.currency!=='IDR'||d.status!=='PAID'||typeof event.id!=='string'||!event.id||event.id.length>200)return false;
 try{
  const db=env.CINVO_RATINGS_DB,row=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(key).first();
  if(!row)return false;
  if(row.amount!==d.amount||(row.payment_id&&row.payment_id!==d.payment_id)||(row.provider_order_id&&row.provider_order_id!==d.order_id))return false;
  const now=Date.now(),eligible="order_key=? AND amount=? AND (payment_id IS NULL OR payment_id=?) AND (provider_order_id IS NULL OR provider_order_id=?)";
  const results=await db.batch([
   db.prepare('INSERT OR IGNORE INTO cinvo_coin_events(event_id,order_key,payment_id,provider_order_id,amount,created_at) SELECT ?,?,?,?,?,? WHERE EXISTS (SELECT 1 FROM cinvo_coin_orders WHERE '+eligible+')').bind(event.id,key,d.payment_id,d.order_id,d.amount,now,key,d.amount,d.payment_id,d.order_id),
   db.prepare("UPDATE cinvo_coin_orders SET payment_id=COALESCE(payment_id,?),provider_order_id=COALESCE(provider_order_id,?),status='PAID',paid_at=COALESCE(paid_at,?),updated_at=? WHERE "+eligible+' AND EXISTS (SELECT 1 FROM cinvo_coin_events WHERE event_id=? AND order_key=? AND payment_id=? AND provider_order_id=? AND amount=?)').bind(d.payment_id,d.order_id,now,now,key,d.amount,d.payment_id,d.order_id,event.id,key,d.payment_id,d.order_id,d.amount)
  ]);
  // D1 counts both the order update and the ledger trigger insertion.
  // A valid first settlement may therefore report two changes; a replay
  // updates the same paid order without re-running the credit trigger.
  return results.every(x=>x.success) && Number.isInteger(results[1]?.meta?.changes) && results[1].meta.changes>=1;
 }catch{return false}
}
export async function coinOrderStatus(req,env,fetcher=fetch){
 if(!env?.CINVO_RATINGS_DB)return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const key=new URL(req.url).searchParams.get('id');if(!uuid.test(key||''))return reply({error:'invalid_request'},400);
  const db=env.CINVO_RATINGS_DB,row=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(key).first();
  if(!row||row.account_key!==user.accountKey)return reply({error:'not_found'},404);
  if(row.status==='PAID')return reply({status:'PAID',amount:row.amount,coins:row.coins});
  if(!row.payment_id||!row.provider_order_id||!env.CGS_APP_API_KEY)return reply({status:row.status,amount:row.amount,coins:row.coins,verification:'pending'});
  if(!await takeCoinLimit(db,user.accountKey,'coin_status',30))return reply({error:'rate_limited'},429);
  try{
   const {response,body}=await upstream('https://pay.zevo.biz.id/api/v1/payments/'+encodeURIComponent(row.payment_id),{headers:{Authorization:'Bearer '+(env.CGS_APP_API_KEY_NEXT||env.CGS_APP_API_KEY)}},fetcher);
   if(!response.ok||body?.payment_id!==row.payment_id||body?.order_id!==row.provider_order_id||body?.amount!==row.amount||body?.requested_amount!==row.amount||body?.currency!=='IDR'||!['PENDING','PAID','EXPIRED','CANCELLED','FAILED'].includes(body?.status))throw Error('provider_mismatch');
   if(body.status==='PAID'){
    const event={id:'reconcile_'+row.payment_id,event:'payment.paid',data:{external_reference:'coin-'+key,payment_id:row.payment_id,order_id:row.provider_order_id,amount:row.amount,currency:'IDR',status:'PAID'}};
    if(!await processCoinPaid(event,env))throw Error('reconciliation_failed');
    return reply({status:'PAID',amount:row.amount,coins:row.coins});
   }
   // Only authenticated provider terminal states may end an attempt locally.
   // A concurrent PAID webhook wins; later confirmed PAID remains creditable.
   if(env.CINVO_CHECKOUT_CHANGE_ENABLED==='true' && ['EXPIRED','CANCELLED','FAILED'].includes(body.status)){
    await db.prepare("UPDATE cinvo_coin_orders SET status=?,updated_at=? WHERE order_key=? AND account_key=? AND status IN ('CREATING','PENDING')").bind(body.status,Date.now(),key,user.accountKey).run();
   }
   const latest=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(key).first();
   if(!latest||latest.account_key!==user.accountKey)throw Error('order_unavailable');
   const expiry=typeof body.expires_at==='string' && Number.isFinite(Date.parse(body.expires_at))?body.expires_at:null;
   return reply({status:latest.status,amount:latest.amount,coins:latest.coins,...(latest.status==='PAID'?{}:{providerStatus:body.status,...(expiry?{expiresAt:expiry}:{})})});
  }catch{
   // Webhook may have committed while provider verification failed. Re-read
   // before reporting pending so an already credited purchase is not hidden.
   const latest=await db.prepare('SELECT * FROM cinvo_coin_orders WHERE order_key=?').bind(key).first();
   if(!latest||latest.account_key!==user.accountKey)throw Error('order_unavailable');
   return reply({status:latest.status,amount:latest.amount,coins:latest.coins,...(latest.status==='PAID'?{}:{verification:'unavailable'})});
  }
 }catch{return reply({error:'unavailable'},503)}
}
export async function coinHistory(req,env){
 if(!readable(env))return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const result=await env.CINVO_RATINGS_DB.prepare('SELECT kind,delta,created_at FROM cinvo_coin_ledger WHERE account_key=? ORDER BY created_at DESC,entry_key DESC LIMIT 50').bind(user.accountKey).all();
  return reply({entries:(result.results||[]).map(row=>({kind:row.kind,delta:row.delta,createdAt:row.created_at}))});
 }catch{return reply({error:'unavailable'},503)}
}

export async function listCoinOrders(req,env){
 if(!readable(env))return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const choices=env.CINVO_CHECKOUT_CHANGE_ENABLED==='true';
  const sql=choices?'SELECT o.order_key,o.package_code,o.status,o.amount,o.coins,o.created_at,o.updated_at,EXISTS(SELECT 1 FROM cinvo_coin_checkout_choices c WHERE c.order_key=o.order_key AND c.account_key=o.account_key) AS left_in_app FROM cinvo_coin_orders o WHERE o.account_key=? ORDER BY o.created_at DESC,o.order_key DESC LIMIT 50':'SELECT order_key,package_code,status,amount,coins,created_at,updated_at FROM cinvo_coin_orders WHERE account_key=? ORDER BY created_at DESC,order_key DESC LIMIT 50';
  const rows=await env.CINVO_RATINGS_DB.prepare(sql).bind(user.accountKey).all();
  return reply({orders:(rows.results||[]).map(r=>({id:r.order_key,package:r.package_code,status:r.status,amount:r.amount,coins:r.coins,createdAt:r.created_at,updatedAt:r.updated_at,...(choices?{leftInApp:r.left_in_app===1}:{})}))});
 }catch{return reply({error:'unavailable'},503)}
}
