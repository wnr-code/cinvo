// Only server-defined diagnostics may be relayed. Never forward client messages,
// video URLs, credentials, account IDs, payment info, or stack traces.
const REPORTS = Object.freeze({
  netshort_catalog_failure: {title:'NetShort: katalog tidak dapat dimuat',description:'Backend CINVO gagal mengambil atau memproses katalog publik NetShort.'},
});
const INTERVAL_MS = 60 * 60 * 1000;
export async function reportServerFailure(kind, env, now = Date.now(), fetcher = fetch) {
  const report = REPORTS[kind];
  if (!report || !env?.LAPORAN_APP_KEY) return {sent:false,reason:'not_configured'};
  // Same category/time bucket has the same relay idempotency key. The relay
  // is responsible for durable deduplication. No secrets are sent to clients.
  const bucket = Math.floor(now / INTERVAL_MS);
  try {
    const response = await fetcher('https://bug.zevo.biz.id/api/v1/report', {
      method:'POST', redirect:'error',
      headers:{'content-type':'application/json','x-app-id':'cinvo','x-app-key':env.LAPORAN_APP_KEY,'idempotency-key':`cinvo-${kind}-${bucket}`},
      body:JSON.stringify({type:'error',title:report.title,description:report.description,app_version:'backend',platform:'cloudflare-worker',metadata:{category:kind}}),
      signal:AbortSignal.timeout(8000),
    });
    return {sent:response.ok};
  } catch { return {sent:false,reason:'relay_unavailable'}; }
}
