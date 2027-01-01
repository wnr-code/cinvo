import {readSession} from './session-core.mjs';
import {monthWindow} from './donation-ranking.mjs';
const reply=(body,status=200)=>Response.json(body,{status,headers:{'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'}});
export function donorTier(total){return total>=100000?'gold':total>=50000?'silver':total>0?'bronze':null}
// Coin purchases and public-ranking-consented donations are distinct sources.
// Neither a pending checkout nor an unverified donation can earn an emblem.
export async function badgeSummary(req,env,now=Date.now()){
 if(env?.CINVO_PROFILE_ENABLED!=='true'||env?.CINVO_COIN_ENABLED!=='true'||!env?.CINVO_RATINGS_DB)return reply({error:'not_available'},503);
 if(req.method!=='GET')return reply({error:'method_not_allowed'},405);
 try{
  const user=await readSession(req,env);if(!user)return reply({error:'unauthorized'},401);
  const {from,to,label}=monthWindow(now),db=env.CINVO_RATINGS_DB;
  const row=await db.prepare("SELECT EXISTS(SELECT 1 FROM cinvo_coin_ledger WHERE account_key=? AND kind='topup' AND delta>0) AS has_coin_crown, COALESCE((SELECT SUM(d.amount) FROM cinvo_donation_rank_claims c JOIN donation_attempts d ON d.attempt_id=c.attempt_id WHERE c.account_key=? AND c.paid_at>=? AND c.paid_at<? AND d.status='PAID'),0) AS donation_total").bind(user.accountKey,user.accountKey,from,to).first();
  const total=Number(row?.donation_total||0);if(!Number.isSafeInteger(total)||total<0)throw Error('invalid_donation_total');
  return reply({coinCrown:row?.has_coin_crown===1,donation:{tier:donorTier(total),month:label,timezone:'Asia/Jakarta'}});
 }catch{return reply({error:'unavailable'},503)}
}
