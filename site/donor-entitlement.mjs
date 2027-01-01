import {readSession} from './session-core.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const json=(data,status=200)=>Response.json(data,{status,headers});
// Entitlement requires both the matched donation and a signed callback event.
// A PAID status obtained by status polling alone must never grant the benefit.
export async function donorEntitlement(request,env) {
 if(request.method!=='GET')return new Response(null,{status:405,headers:{...headers,Allow:'GET'}});
 if(env?.CINVO_DONOR_PIP_ENABLED!=='true'||env?.CINVO_DONOR_PIP_SCHEMA!=='true'||!env?.DONATION_DB)return json({error:'unavailable'},503);
 try {
  const session=await readSession(request,env);if(!session)return json({error:'unauthorized'},401);
  const sql="SELECT EXISTS(SELECT 1 FROM donation_attempts d JOIN donation_events e ON e.attempt_id=d.attempt_id AND e.payment_id=d.payment_id WHERE d.status='PAID' AND d.amount>0 AND (EXISTS(SELECT 1 FROM cinvo_private_donor_claims c WHERE c.attempt_id=d.attempt_id AND c.account_key=?) OR EXISTS(SELECT 1 FROM cinvo_donation_rank_claims r WHERE r.attempt_id=d.attempt_id AND r.account_key=? AND r.paid_at IS NOT NULL))) AS eligible";
  const row=await env.DONATION_DB.prepare(sql).bind(session.accountKey,session.accountKey).first();
  if(!row || ![0,1].includes(row.eligible))return json({error:'unavailable'},503);
  return json({eligible:row.eligible===1});
 }catch{return json({error:'unavailable'},503)}
}
