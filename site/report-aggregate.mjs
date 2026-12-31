import {reportServerFailure} from './report-relay.mjs';
import {reportDefinition} from './report-catalog.mjs';

export const REPORT_WINDOW_MS=15*60*1000;
const RETAIN_MS=7*24*60*60*1000;
const LEASE_MS=2*60*1000;
const DISPATCH_WINDOW_MS=5*60*1000;
const DISPATCH_LIMIT=5;
export async function addReportAggregate(db,event,stage,version,now=Date.now()) {
  if(!reportDefinition(event)) throw new Error('unsupported_report');
  const bucket=Math.floor(now/REPORT_WINDOW_MS)*REPORT_WINDOW_MS;
  await db.prepare(`INSERT INTO cinvo_report_buckets (event,stage,version,bucket,count,first_at,last_at) VALUES (?,?,?,?,1,?,?) ON CONFLICT(event,stage,version,bucket) DO UPDATE SET count=count+1,last_at=MAX(last_at,excluded.last_at)`).bind(event,stage||'unspecified',version||'unknown',bucket,now,now).run();
}
export async function flushReportAggregates(env,now=Date.now(),send=reportServerFailure,limit=25) {
  if(!env?.DONATION_DB || !env?.LAPORAN_APP_KEY) return {sent:0,failed:0};
  let sent=0,failed=0;
  for(let i=0;i<limit;i++) {
    const token=crypto.randomUUID();
    const row=await env.DONATION_DB.prepare(`UPDATE cinvo_report_buckets SET lease_token=?,lease_until=? WHERE rowid=(SELECT rowid FROM cinvo_report_buckets WHERE bucket<=? AND sent_at IS NULL AND (lease_until IS NULL OR lease_until<?) ORDER BY bucket ASC LIMIT 1) RETURNING event,stage,version,bucket,count,first_at,last_at`).bind(token,now+LEASE_MS,now-REPORT_WINDOW_MS,now).first();
    if(!row) break;
    const budgetBucket=Math.floor(now/DISPATCH_WINDOW_MS)*DISPATCH_WINDOW_MS;
    const budget=await env.DONATION_DB.prepare(`INSERT INTO cinvo_report_dispatch_budget(bucket,attempts) VALUES (?,1) ON CONFLICT(bucket) DO UPDATE SET attempts=attempts+1 WHERE attempts<? RETURNING attempts`).bind(budgetBucket,DISPATCH_LIMIT).first();
    if(!budget) {
      await env.DONATION_DB.prepare('UPDATE cinvo_report_buckets SET lease_token=NULL,lease_until=NULL WHERE event=? AND stage=? AND version=? AND bucket=? AND lease_token=?').bind(row.event,row.stage,row.version,row.bucket,token).run();
      break;
    }
    const result=await send(row.event,env,now,fetch,15000,row.version,row.stage==='unspecified'?undefined:row.stage,{bucket:row.bucket,count:row.count,firstAt:row.first_at,lastAt:row.last_at});
    if(result.sent) {
      await env.DONATION_DB.prepare('UPDATE cinvo_report_buckets SET sent_at=?,lease_token=NULL,lease_until=NULL WHERE event=? AND stage=? AND version=? AND bucket=? AND lease_token=?').bind(now,row.event,row.stage,row.version,row.bucket,token).run();
      sent++;
    } else {
      await env.DONATION_DB.prepare('UPDATE cinvo_report_buckets SET lease_token=NULL,lease_until=? WHERE event=? AND stage=? AND version=? AND bucket=? AND lease_token=?').bind(now+5*60*1000,row.event,row.stage,row.version,row.bucket,token).run();
      failed++;
    }
  }
  await env.DONATION_DB.prepare('DELETE FROM cinvo_report_buckets WHERE sent_at IS NOT NULL AND sent_at<?').bind(now-RETAIN_MS).run();
  await env.DONATION_DB.prepare('DELETE FROM cinvo_report_dispatch_budget WHERE bucket<?').bind(now-RETAIN_MS).run();
  return {sent,failed};
}
export async function flushOnTraffic(env,cache=globalThis.caches?.default) {
  if(!env?.DONATION_DB || !env?.LAPORAN_APP_KEY || !cache) return;
  const key=new Request('https://cinvo.zevo.biz.id/_report-flush-throttle');
  try {
    if(await cache.match(key)) return;
    await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=300'}}));
    await flushReportAggregates(env);
  } catch {}
}

export async function queueBackendReport(env,event,cache=globalThis.caches?.default) {
  if(!env?.DONATION_DB || !env?.LAPORAN_APP_KEY || !cache || !reportDefinition(event)) return;
  const key=new Request('https://cinvo.zevo.biz.id/_report-backend-sample/'+event);
  try {
    if(await cache.match(key)) return;
    await addReportAggregate(env.DONATION_DB,event,undefined,'backend');
    await cache.put(key,new Response('',{headers:{'Cache-Control':'public, max-age=60'}}));
  } catch {}
}
