// Only server-defined diagnostics may be relayed. Never forward client messages,
// video URLs, credentials, account IDs, payment info, or stack traces.
const REPORTS = Object.freeze({
  android_crash: {title:'Android: aplikasi berhenti',description:'Aplikasi CINVO melaporkan penghentian tak terduga pada sesi sebelumnya.'},
  android_shortmax_video_failure: {title:'Android: video ShortMax gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video ShortMax.'},
  android_netshort_video_failure: {title:'Android: video NetShort gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video NetShort.'},
  android_flickreels_video_failure: {title:'Android: video FlickReels gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video FlickReels.'},
  android_reelshort_video_failure: {title:'Android: video ReelShort gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video ReelShort.'},
  android_reelshort_client_fetch_failure: {title:'Android: halaman ReelShort gagal diambil',description:'Aplikasi CINVO melaporkan kegagalan mengambil halaman ReelShort dari jaringan pengguna.'},
  android_moboreels_video_failure: {title:'Android: video MoboReels gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video MoboReels.'},
  android_sereal_video_failure: {title:'Android: video Sereal+ gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video Sereal+.'},
  android_video_failure: {title:'Android: video gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video.'},
  android_image_failure: {title:'Android: gambar gagal dimuat',description:'Aplikasi CINVO melaporkan kegagalan memuat gambar katalog.'},
  netshort_catalog_failure: {title:'NetShort: katalog tidak dapat dimuat',description:'Backend CINVO gagal mengambil atau memproses katalog publik NetShort.'},
});
const INTERVAL_MS = 60 * 60 * 1000;
export async function reportServerFailure(kind, env, now = Date.now(), fetcher = fetch, timeoutMs = 8000) {
  const report = REPORTS[kind];
  if (!report || !env?.LAPORAN_APP_KEY) return {sent:false,reason:'not_configured'};
  // Same category/time bucket has the same relay idempotency key. The relay
  // is responsible for durable deduplication. No secrets are sent to clients.
  const bucket = Math.floor(now / INTERVAL_MS);
  try {
    const response = await fetcher('https://bug.zevo.biz.id/api/v1/report', {
      method:'POST', redirect:'manual',
      headers:{'content-type':'application/json','x-app-id':'cinvo','x-app-key':env.LAPORAN_APP_KEY,'idempotency-key':`cinvo-${kind}-${bucket}`},
      body:JSON.stringify({type:kind==='android_crash'?'crash':'error',title:report.title,description:report.description,app_version:kind.startsWith('android_')?'unknown':'backend',platform:kind.startsWith('android_')?'android':'cloudflare-worker',metadata:{category:kind}}),
      signal:AbortSignal.timeout(timeoutMs),
    });
    return {sent:response.ok};
  } catch { return {sent:false,reason:'relay_unavailable'}; }
}
