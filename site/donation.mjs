import {readDonationSession} from './session-core.mjs';

const ORIGIN='https://pay.zevo.biz.id';
const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const paymentId=/^pay_[A-Za-z0-9_-]{3,100}$/;
const orderId=/^ord_[A-Za-z0-9_-]{3,100}$/;
async function jsonLimited(request,max=4096){if(!request.body)return null;const reader=request.body.getReader(),chunks=[];let n=0;try{for(;;){const x=await reader.read();if(x.done)break;n+=x.value.length;if(n>max){await reader.cancel();return null}chunks.push(x.value)}let bytes=new Uint8Array(n),p=0;for(const x of chunks){bytes.set(x,p);p+=x.length}return JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes))}catch{return null}}
function validCheckout(value){try{const u=new URL(value);return u.origin===ORIGIN&&!u.username&&!u.password&&!u.hash&&/^\/checkout\/[A-Za-z0-9_-]{16,256}$/.test(u.pathname)?u.href:null}catch{return null}}
async function upstreamJson(url,opts={},fetcher=fetch){const response=await fetcher(url,{...opts,redirect:'manual',signal:AbortSignal.timeout(12000)});const body=await jsonLimited(response,131072);return {response,body}}
async function rateLimit(request,env){
 const ip=request.headers.get('CF-Connecting-IP');if(!ip||ip.length>80||!env.CGS_WH_SECRET)return false;
 const secret=await crypto.subtle.importKey('raw',new TextEncoder().encode(env.CGS_WH_SECRET),{name:'HMAC',hash:'SHA-256'},false,['sign']);
 const digest=new Uint8Array(await crypto.subtle.sign('HMAC',secret,new TextEncoder().encode('cinvo-donation-limit:'+ip)));const key=Array.from(digest,b=>b.toString(16).padStart(2,'0')).join('');const bucket=Math.floor(Date.now()/600000);
 if(Math.random()<0.01)await env.DONATION_DB.prepare('DELETE FROM donation_limits WHERE bucket<?').bind(bucket-144).run();
 const row=await env.DONATION_DB.prepare('INSERT INTO donation_limits (key,bucket,count) VALUES (?,?,1) ON CONFLICT(key,bucket) DO UPDATE SET count=count+1 WHERE count<8 RETURNING count').bind(key,bucket).first();
 return !!row;
}
export async function donationMethods(request,env,fetcher=fetch){
 if(request.method!=='GET')return reply({error:'method_not_allowed'},405);
 if(!env.DONATION_DB||!env.CGS_APP_API_KEY)return reply({error:'not_configured'},503);
 try{const {response,body}=await upstreamJson(ORIGIN+'/api/v1/payment-methods',{},fetcher);if(!response.ok||!Array.isArray(body?.data))throw Error();const q=body.data.find(x=>x.id==='midtrans-qris'&&x.status==='available');if(!q)return reply({error:'method_unavailable'},503);return reply({methods:[{id:q.id,label:'QRIS',min_amount:Math.max(1,Number(q.min_price)||1),max_amount:Math.min(10000000,Number(q.max_price)||10000000)}]})}catch{return reply({error:'service_unavailable'},503)}
}
export async function createDonation(request,env,fetcher=fetch){
 if(request.method!=='POST')return reply({error:'method_not_allowed'},405);
 if(!env.DONATION_DB||!env.CGS_APP_API_KEY||!env.CGS_WH_SECRET)return reply({error:'not_configured'},503);
 if(request.headers.get('Origin')!=='https://cinvo.zevo.biz.id'||!/^application\/json(?:\s*;|$)/i.test(request.headers.get('Content-Type')||''))return reply({error:'invalid_origin'},403);
 const v=await jsonLimited(request);if(!v||typeof v!=='object'||Array.isArray(v)||Object.keys(v).some(k=>!['attemptId','amount','method','showRanking','linkDonor'].includes(k))||!uuid.test(v.attemptId||'')||!Number.isSafeInteger(v.amount)||v.amount<1||v.amount>10000000||v.method!=='midtrans-qris'||(v.showRanking!==undefined && typeof v.showRanking!=='boolean')||(v.linkDonor!==undefined && typeof v.linkDonor!=='boolean'))return reply({error:'invalid_request'},400);
 try{
  let rankAccount=null,donorAccount=null;
  if(v.linkDonor===true){
   if(env.CINVO_DONOR_PIP_ENABLED!=='true'||env.CINVO_DONOR_PIP_SCHEMA!=='true')return reply({error:'donor_benefit_not_available'},503);
   donorAccount=await readDonationSession(request,env);if(!donorAccount)return reply({error:'donor_sign_in_required'},401);
  }
  if(v.showRanking===true){if(env.CINVO_DONOR_RANKING_ENABLED!=='true'||env.CINVO_DONOR_RANKING_SCHEMA!=='true')return reply({error:'ranking_not_available'},503);rankAccount=await readDonationSession(request,env);if(!rankAccount)return reply({error:'ranking_sign_in_required'},401)}
  if(!await rateLimit(request,env))return reply({error:'rate_limited'},429);
  const methods=await upstreamJson(ORIGIN+'/api/v1/payment-methods',{},fetcher),method=methods.body?.data?.find(x=>x.id===v.method&&x.status==='available');
  if(!methods.response.ok||!method)return reply({error:'method_unavailable'},503);
  if(v.amount<(Number(method.min_price)||1)||v.amount>(Number(method.max_price)||10000000))return reply({error:'amount_out_of_range'},400);
  const now=Date.now();let inserted;
  if(v.showRanking===true && v.linkDonor!==true){
   const existing=await env.DONATION_DB.prepare('SELECT account_key FROM cinvo_donation_rank_claims WHERE attempt_id=?').bind(v.attemptId).first();
   if(!existing){
    // Existing anonymous attempts cannot be claimed after creation.
    if(await env.DONATION_DB.prepare('SELECT * FROM donation_attempts WHERE attempt_id=?').bind(v.attemptId).first())return reply({error:'attempt_conflict'},409);
    // Creating the attempt and public consent must be atomic: otherwise a
    // failed insert can strand the attempt or allow a later ownership claim.
    const results=await env.DONATION_DB.batch([
     env.DONATION_DB.prepare("INSERT INTO donation_attempts(attempt_id,amount,method,status,created_at,updated_at) VALUES (?,?,?,'CREATING',?,?)").bind(v.attemptId,v.amount,v.method,now,now),
     env.DONATION_DB.prepare('INSERT INTO cinvo_donation_rank_claims(attempt_id,account_key,consent_at,paid_at) VALUES(?,?,?,NULL)').bind(v.attemptId,rankAccount.accountKey,now)
    ]);
    if(results.some(x=>!x.success))throw Error('claim_write_failed');inserted=results[0];
   }
  }
  if(env.CINVO_DONOR_PIP_SCHEMA==='true'){
   const claim=await env.DONATION_DB.prepare('SELECT account_key FROM cinvo_private_donor_claims WHERE attempt_id=?').bind(v.attemptId).first();
   if(claim && (v.linkDonor!==true || claim.account_key!==donorAccount?.accountKey))return reply({error:'attempt_conflict'},409);
   if(v.linkDonor===true && !claim){
    if(await env.DONATION_DB.prepare('SELECT * FROM donation_attempts WHERE attempt_id=?').bind(v.attemptId).first())return reply({error:'attempt_conflict'},409);
    // A new attempt and its private ownership are created atomically. An existing
    // attempt can never be claimed later using only a known attempt identifier.
    const writes=[
     env.DONATION_DB.prepare("INSERT INTO donation_attempts(attempt_id,amount,method,status,created_at,updated_at) VALUES (?,?,?,'CREATING',?,?)").bind(v.attemptId,v.amount,v.method,now,now),
     env.DONATION_DB.prepare('INSERT INTO cinvo_private_donor_claims(attempt_id,account_key,consent_at) VALUES(?,?,?)').bind(v.attemptId,donorAccount.accountKey,now)
    ];
    if(v.showRanking===true)writes.push(env.DONATION_DB.prepare('INSERT INTO cinvo_donation_rank_claims(attempt_id,account_key,consent_at,paid_at) VALUES(?,?,?,NULL)').bind(v.attemptId,rankAccount.accountKey,now));
    const results=await env.DONATION_DB.batch(writes);
    if(results.some(x=>!x.success))throw Error('claim_write_failed');inserted=results[0];
   }
  }
  if(!inserted)inserted=await env.DONATION_DB.prepare("INSERT OR IGNORE INTO donation_attempts(attempt_id,amount,method,status,created_at,updated_at) VALUES (?,?,?,'CREATING',?,?)").bind(v.attemptId,v.amount,v.method,now,now).run();
  const row=await env.DONATION_DB.prepare('SELECT * FROM donation_attempts WHERE attempt_id=?').bind(v.attemptId).first();
  if(!row||row.amount!==v.amount||row.method!==v.method)return reply({error:'attempt_conflict'},409);
  if(env.CINVO_DONOR_RANKING_SCHEMA==='true') {
   const existing=await env.DONATION_DB.prepare('SELECT account_key FROM cinvo_donation_rank_claims WHERE attempt_id=?').bind(v.attemptId).first();
   if(v.showRanking===true) {
    if(existing && existing.account_key!==rankAccount.accountKey)return reply({error:'attempt_conflict'},409);
    if(!existing)return reply({error:'attempt_conflict'},409);
   } else if(existing) return reply({error:'attempt_conflict'},409);
  }
  if(row.status==='PAID')return reply({status:'PAID'});
  if(now-row.created_at>47*3600000)return reply({error:'attempt_expired'},409);
  const payload={amount:v.amount,currency:'IDR',payment_method:v.method,external_reference:v.attemptId,description:'Donasi sukarela untuk CINVO',return_url:'https://cinvo.zevo.biz.id/donasi'};
  const {response,body}=await upstreamJson(ORIGIN+'/api/v1/payments/create',{method:'POST',headers:{'Authorization':'Bearer '+(env.CGS_APP_API_KEY_NEXT||env.CGS_APP_API_KEY),'Idempotency-Key':'cinvo-'+v.attemptId,'Content-Type':'application/json'},body:JSON.stringify(payload)},fetcher);
  if(!response.ok){const code=body?.error?.code;if(code==='amount_requires_rounding')return reply({error:'amount_requires_rounding',message:'Nominal tidak sesuai kelipatan penyedia. Pilih nominal lain; pembulatan tidak dilakukan otomatis.'},400);return reply({error:'payment_unavailable'},503)}
  if(!body||!paymentId.test(body.payment_id||'')||!orderId.test(body.order_id||'')||body.amount!==v.amount||body.requested_amount!==v.amount||body.currency!=='IDR')return reply({error:'invalid_provider_response'},502);
  const checkout=validCheckout(body.checkout_url);if(!checkout)return reply({error:'invalid_provider_response'},502);
  const written=await env.DONATION_DB.prepare("UPDATE donation_attempts SET payment_id=?,order_id=?,status=CASE WHEN status='PAID' THEN 'PAID' ELSE 'PENDING' END,updated_at=? WHERE attempt_id=? AND (payment_id IS NULL OR payment_id=?) AND (order_id IS NULL OR order_id=?)").bind(body.payment_id,body.order_id,Date.now(),v.attemptId,body.payment_id,body.order_id).run();
  if(!written.success||written.meta.changes!==1)return reply({error:'storage_unavailable'},503);
  if(response.status===202||body.provider_checkout_ready===false)return reply({status:'CREATING',message:'Pembayaran sedang disiapkan. Coba lagi tanpa mengubah nominal.'},202);
  const qr=body.payment_instructions?.qr_string;
  if(typeof qr!=='string'||qr.length<20||qr.length>2000||!/^000201[\x20-\x7e]+$/.test(qr))return reply({status:'CREATING',message:'QRIS belum tersedia. Coba lagi dengan nominal yang sama.'},202);
  return reply({status:'PENDING',amount:v.amount,qrString:qr});
 }catch{return reply({error:'payment_unavailable'},503)}
}
export async function donationStatus(request,env,fetcher=fetch){
 if(request.method!=='GET')return reply({error:'method_not_allowed'},405);
 if(!env.DONATION_DB||!env.CGS_APP_API_KEY)return reply({error:'not_configured'},503);
 const id=new URL(request.url).searchParams.get('attempt');if(!uuid.test(id||''))return reply({error:'invalid_request'},400);
 try{if(!await rateLimit(request,env))return reply({error:'rate_limited'},429);const row=await env.DONATION_DB.prepare('SELECT * FROM donation_attempts WHERE attempt_id=?').bind(id).first();if(!row)return reply({error:'not_found'},404);if(!row.payment_id)return reply({status:'CREATING'});
  const {response,body}=await upstreamJson(ORIGIN+'/api/v1/payments/'+encodeURIComponent(row.payment_id),{headers:{'Authorization':'Bearer '+(env.CGS_APP_API_KEY_NEXT||env.CGS_APP_API_KEY)}},fetcher);
  if(!response.ok||body?.payment_id!==row.payment_id||body.order_id!==row.order_id||body.amount!==row.amount||body.currency!=='IDR'||!['PENDING','PAID','EXPIRED','CANCELLED','FAILED'].includes(body.status))return reply({error:'status_unavailable'},503);
  await env.DONATION_DB.prepare("UPDATE donation_attempts SET status=CASE WHEN status='PAID' THEN 'PAID' ELSE ? END,updated_at=? WHERE attempt_id=?").bind(body.status,Date.now(),id).run();
  return reply({status:row.status==='PAID'?'PAID':body.status,amount:row.amount});
 }catch{return reply({error:'status_unavailable'},503)}
}
// Do not let Date.parse silently normalize impossible dates into another month.
export function confirmedPaymentTimestamp(value){
 if(typeof value!=='string')return null;
 const m=/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.\d{1,3})?(Z|[+-]\d{2}:\d{2})$/.exec(value);
 if(!m)return null;
 const [,ys,mos,ds,hs,mis,ss,zone]=m,year=Number(ys),month=Number(mos),day=Number(ds),hour=Number(hs),minute=Number(mis),second=Number(ss);
 if(month<1||month>12||day<1||day>31||hour>23||minute>59||second>59)return null;
 const date=new Date(0);date.setUTCFullYear(year,month-1,day);date.setUTCHours(0,0,0,0);
 if(date.getUTCFullYear()!==year||date.getUTCMonth()!==month-1||date.getUTCDate()!==day)return null;
 if(zone!=='Z'&&(Number(zone.slice(1,3))>23||Number(zone.slice(4,6))>59))return null;
 const parsed=Date.parse(value);return Number.isFinite(parsed)?parsed:null;
}

export async function processDonationPaid(event,env){
 const data=event?.data;if(!env.DONATION_DB||!uuid.test(data?.external_reference||'')||!paymentId.test(data?.payment_id||'')||!orderId.test(data?.order_id||'')||!Number.isSafeInteger(data?.amount)||data.currency!=='IDR'||data.status!=='PAID')return false;
 try{
  const attempt=await env.DONATION_DB.prepare('SELECT * FROM donation_attempts WHERE attempt_id=?').bind(data.external_reference).first();
  if(!attempt||attempt.amount!==data.amount||(attempt.payment_id&&attempt.payment_id!==data.payment_id)||(attempt.order_id&&attempt.order_id!==data.order_id))return false;
  let paidAt=null;
  if(env.CINVO_DONOR_RANKING_SCHEMA==='true'){
   if(data.paid_at_source==='provider_paid_at'){
    const parsed=confirmedPaymentTimestamp(data.paid_at),now=Date.now();
    if(parsed!==null&&parsed>=attempt.created_at-300000&&parsed<=now+60000)paidAt=parsed;
   }
   // Missing authoritative time must not block payment settlement or keep
   // retrying the webhook. The rank claim remains unranked for review.
  }
  const statements=[
   env.DONATION_DB.prepare('INSERT OR IGNORE INTO donation_events(event_id,attempt_id,payment_id,created_at) VALUES (?,?,?,?)').bind(event.id,data.external_reference,data.payment_id,Date.now()),
   env.DONATION_DB.prepare("UPDATE donation_attempts SET payment_id=?,order_id=?,status='PAID',updated_at=? WHERE attempt_id=? AND amount=? AND (payment_id IS NULL OR payment_id=?) AND (order_id IS NULL OR order_id=?) AND EXISTS (SELECT 1 FROM donation_events WHERE event_id=? AND attempt_id=? AND payment_id=?)").bind(data.payment_id,data.order_id,Date.now(),data.external_reference,data.amount,data.payment_id,data.order_id,event.id,data.external_reference,data.payment_id)
  ];
  if(paidAt!==null)statements.push(env.DONATION_DB.prepare("UPDATE cinvo_donation_rank_claims SET paid_at=COALESCE(paid_at,?) WHERE attempt_id=? AND EXISTS (SELECT 1 FROM donation_attempts WHERE attempt_id=? AND status='PAID' AND amount=? AND payment_id=? AND order_id=?) AND EXISTS (SELECT 1 FROM donation_events WHERE event_id=? AND attempt_id=? AND payment_id=?)").bind(paidAt,data.external_reference,data.external_reference,data.amount,data.payment_id,data.order_id,event.id,data.external_reference,data.payment_id));
  const results=await env.DONATION_DB.batch(statements);
  return results.every(x=>x.success)&&results[1].meta.changes===1;
 }catch{return false}
}
