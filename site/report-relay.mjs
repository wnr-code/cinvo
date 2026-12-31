

import {reportDefinition, REPORT_STAGES} from './report-catalog.mjs';

export async function reportServerFailure(kind, env, now = Date.now(), fetcher = fetch, timeoutMs = 8000, version = 'unknown', stage = undefined, aggregate = undefined) {
  const report = reportDefinition(kind);
  if (!report || !env?.LAPORAN_APP_KEY) return {sent:false,reason:'not_configured'};


  const safeVersion = typeof version === 'string' && /^[0-9]{1,4}(?:\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,20})?$/.test(version) ? version : 'unknown';
  const safeStage = kind.includes('video_failure') && REPORT_STAGES.has(stage) ? stage : undefined;
  const batch = aggregate && Number.isSafeInteger(aggregate.bucket) && Number.isSafeInteger(aggregate.count) && aggregate.count>0 && Number.isSafeInteger(aggregate.firstAt) && Number.isSafeInteger(aggregate.lastAt) ? aggregate : undefined;
  try {
    const response = await fetcher('https://bug.zevo.biz.id/api/v1/report', {
      method:'POST', redirect:'manual',
      headers:{'content-type':'application/json','x-app-id':'cinvo','x-app-key':env.LAPORAN_APP_KEY,'idempotency-key':`cinvo-${kind}${safeStage ? '-'+safeStage : ''}${batch ? '-'+safeVersion+'-'+batch.bucket : ''}`},
      body:JSON.stringify({type:kind==='android_crash'?'crash':'error',title:report.title,description:report.description+(batch ? ` Laporan diterima: ${batch.count}; rentang: ${new Date(batch.firstAt).toISOString()} – ${new Date(batch.lastAt).toISOString()}.` : ''),app_version:kind.startsWith('android_')?safeVersion:'backend',platform:kind.startsWith('android_')?'android':'cloudflare-worker',metadata:{category:kind,...(safeStage ? {stage:safeStage} : {}),...(batch ? {count:batch.count,window_start:batch.bucket} : {})}}),
      signal:AbortSignal.timeout(timeoutMs),
    });
    return {sent:response.ok};
  } catch { return {sent:false,reason:'relay_unavailable'}; }
}
