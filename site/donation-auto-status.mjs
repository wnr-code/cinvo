// A lightweight, bounded check of the webhook-confirmed local donation state.
// It never creates a payment or asks the provider to settle anything.
const uuid=/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
export async function donationAutoStatus(request,env){
 if(request.method!=='GET')return reply({error:'method_not_allowed'},405);
 if(!env?.DONATION_DB||!env?.CGS_WH_SECRET)return reply({error:'not_configured'},503);
 const id=new URL(request.url).searchParams.get('attempt');if(!uuid.test(id||''))return reply({error:'invalid_request'},400);
 const ip=request.headers.get('CF-Connecting-IP');if(!ip||ip.length>80)return reply({error:'rate_limited'},429);
 try{
  const secret=await crypto.subtle.importKey('raw',new TextEncoder().encode(env.CGS_WH_SECRET),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const hash=new Uint8Array(await crypto.subtle.sign('HMAC',secret,new TextEncoder().encode('cinvo-donation-auto-status:'+ip)));
  const key=Array.from(hash,b=>b.toString(16).padStart(2,'0')).join('');const bucket=Math.floor(Date.now()/600000);
  const allowed=await env.DONATION_DB.prepare('INSERT INTO donation_limits (key,bucket,count) VALUES (?,?,1) ON CONFLICT(key,bucket) DO UPDATE SET count=count+1 WHERE count<40 RETURNING count').bind(key,bucket).first();
  if(!allowed)return reply({error:'rate_limited'},429);
  const row=await env.DONATION_DB.prepare('SELECT status FROM donation_attempts WHERE attempt_id=?').bind(id).first();
  if(!row)return reply({error:'not_found'},404);
  if(!['CREATING','PENDING','PAID','EXPIRED','CANCELLED','FAILED'].includes(row.status))return reply({error:'status_unavailable'},503);
  return reply({status:row.status});
 }catch{return reply({error:'status_unavailable'},503)}
}
