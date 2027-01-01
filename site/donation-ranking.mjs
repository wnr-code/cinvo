import {readDonationSession} from './session-core.mjs';
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const json=(data,status=200)=>Response.json(data,{status,headers});
const HOUR=3600000, OFFSET=7*HOUR;
export function monthWindow(now=Date.now()) {
 const d=new Date(now+OFFSET),year=d.getUTCFullYear(),month=d.getUTCMonth();
 return {from:Date.UTC(year,month,1)-OFFSET,to:Date.UTC(year,month+1,1)-OFFSET,label:`${year}-${String(month+1).padStart(2,'0')}`};
}
export async function donationAccount(req,env) {
 if(req.method!=='GET')return new Response(null,{status:405,headers:{...headers,Allow:'GET'}});
 const rankingAvailable=env?.CINVO_DONOR_RANKING_ENABLED==='true'&&env?.CINVO_DONOR_RANKING_SCHEMA==='true';
 const donorBenefitAvailable=env?.CINVO_DONOR_PIP_ENABLED==='true'&&env?.CINVO_DONOR_PIP_SCHEMA==='true';
 if(!rankingAvailable&&!donorBenefitAvailable)return json({signedIn:false});
 try {
  const session=await readDonationSession(req,env);if(!session)return json({signedIn:false});
  let displayName=session.displayName;
  if(env.CINVO_PROFILE_ENABLED==='true'){
   const profile=await env.CINVO_RATINGS_DB.prepare('SELECT display_name FROM cinvo_public_profiles WHERE account_key=?').bind(session.accountKey).first();
   displayName=profile?.display_name||displayName;
  }
  return json({signedIn:true,displayName,rankingAvailable,donorBenefitAvailable});
 }catch{return json({error:'unavailable'},503)}
}
export async function donationLeaderboard(req,env,now=Date.now()) {
 if(req.method!=='GET')return new Response(null,{status:405,headers:{...headers,Allow:'GET'}});
 if(env?.CINVO_DONOR_RANKING_ENABLED!=='true'||env?.CINVO_DONOR_RANKING_SCHEMA!=='true'||!env?.DONATION_DB)return json({error:'not_configured'},503);
 try {
  const {from,to,label}=monthWindow(now);
  const profileOn=env.CINVO_PROFILE_ENABLED==='true';
  const name=profileOn?'COALESCE(p.display_name,a.display_name)':'a.display_name';
  const join=profileOn?' LEFT JOIN cinvo_public_profiles p ON p.account_key=c.account_key':'';
  const sql="SELECT "+name+" AS name, SUM(d.amount) AS total, COUNT(*) AS donations FROM cinvo_donation_rank_claims c JOIN donation_attempts d ON d.attempt_id=c.attempt_id JOIN cinvo_accounts a ON a.account_key=c.account_key"+join+" WHERE c.paid_at>=? AND c.paid_at<? AND d.status='PAID' GROUP BY c.account_key,"+name+" ORDER BY total DESC,c.account_key ASC LIMIT 50";
  const rows=await env.DONATION_DB.prepare(sql).bind(from,to).all();
  const entries=(rows.results||[]).filter(x=>typeof x.name==='string' && x.name.length>0 && x.name.length<=120 && Number.isSafeInteger(x.total) && x.total>0 && Number.isSafeInteger(x.donations) && x.donations>0).map(x=>({name:x.name,total:x.total,donations:x.donations}));
  return json({month:label,timezone:'Asia/Jakarta',entries});
 }catch{return json({error:'unavailable'},503)}
}
