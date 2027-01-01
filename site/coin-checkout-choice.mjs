import {readSession} from './session-core.mjs';
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
// Records only the user's UI choice. It does not cancel the provider payment.
export async function leaveCheckout(req,env){
 if(!env?.CINVO_RATINGS_DB || env?.CINVO_CHECKOUT_CHANGE_ENABLED!=='true')return reply({error:'not_available'},503);
 if(req.method!=='POST')return reply({error:'method_not_allowed'},405);
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('content-type')||''))return reply({error:'invalid_request'},400);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const length=req.headers.get('content-length');if(length && (!/^\d+$/.test(length)||Number(length)>1024))return reply({error:'invalid_request'},400);
  const reader=req.body?.getReader();if(!reader)return reply({error:'invalid_request'},400);
  let size=0,chunks=[];for(;;){const part=await reader.read();if(part.done)break;size+=part.value.length;if(size>1024){await reader.cancel();return reply({error:'invalid_request'},400)}chunks.push(part.value)}
  const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.length}
  let data;try{data=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes))}catch{return reply({error:'invalid_request'},400)}
  if(!data||typeof data!=='object'||Array.isArray(data)||Object.keys(data).some(k=>k!=='id')||!uuid.test(data.id||''))return reply({error:'invalid_request'},400);
  const db=env.CINVO_RATINGS_DB,row=await db.prepare('SELECT status FROM cinvo_coin_orders WHERE order_key=? AND account_key=?').bind(data.id,user.accountKey).first();
  if(!row)return reply({error:'not_found'},404);
  if(row.status==='PAID')return reply({status:'PAID'},409);
  if(!['CREATING','PENDING','EXPIRED','CANCELLED','FAILED'].includes(row.status))return reply({error:'unavailable'},503);
  // Preserve the original order, settlement path, and ledger. Idempotent for retries.
  await db.prepare('INSERT OR IGNORE INTO cinvo_coin_checkout_choices(order_key,account_key,left_at) SELECT order_key,account_key,? FROM cinvo_coin_orders WHERE order_key=? AND account_key=?').bind(Date.now(),data.id,user.accountKey).run();
  const current=await db.prepare('SELECT status FROM cinvo_coin_orders WHERE order_key=? AND account_key=?').bind(data.id,user.accountKey).first();
  if(!current)return reply({error:'unavailable'},503);
  if(current.status==='PAID')return reply({status:'PAID'},409);
  return reply({status:'LEFT_IN_APP',providerCancellationConfirmed:false,previousQrMayStillBePayable:true});
 }catch{return reply({error:'unavailable'},503)}
}
