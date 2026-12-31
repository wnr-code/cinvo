

const REPORTS = Object.freeze({
  android_crash: {title:'Android: aplikasi berhenti',description:'Aplikasi CINVO melaporkan penghentian tak terduga pada sesi sebelumnya.'},
  android_caption_failure: {title:'Android: terjemahan otomatis gagal',description:'Pemrosesan terjemahan otomatis CINVO gagal atau terhenti.'},
  android_shortmax_video_failure: {title:'Android: video ShortMax gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video ShortMax.'},
  android_netshort_video_failure: {title:'Android: video NetShort gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video NetShort.'},
  android_flickreels_video_failure: {title:'Android: video FlickReels gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video FlickReels.'},
  android_reelshort_video_failure: {title:'Android: video ReelShort gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video ReelShort.'},
  android_reelshort_client_fetch_failure: {title:'Android: halaman ReelShort gagal diambil',description:'Aplikasi CINVO melaporkan kegagalan mengambil halaman ReelShort dari jaringan pengguna.'},
  android_moboreels_video_failure: {title:'Android: video MoboReels gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video MoboReels.'},
  android_sereal_video_failure: {title:'Android: video Sereal+ gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video Sereal+.'},
  android_video_failure: {title:'Android: video gagal diputar',description:'Pemutar CINVO melaporkan kegagalan memuat atau memutar video.'},
  android_image_failure: {title:'Android: gambar gagal dimuat',description:'Aplikasi CINVO melaporkan kegagalan memuat gambar katalog.'},
  android_caption_speech_model_failure: {title:'Android: model ucapan gagal disiapkan',description:'Model suara untuk subtitle otomatis gagal disiapkan.'},
  android_caption_speech_recognition_failure: {title:'Android: pengenalan ucapan gagal',description:'Pemrosesan audio untuk subtitle otomatis gagal.'},
  android_caption_translation_model_failure: {title:'Android: model terjemahan gagal disiapkan',description:'Model terjemahan untuk subtitle otomatis gagal disiapkan.'},
  android_caption_translation_inference_failure: {title:'Android: penerjemahan subtitle gagal',description:'Proses penerjemahan subtitle otomatis gagal.'},
  android_caption_translation_empty_result: {title:'Android: terjemahan subtitle kosong',description:'Penerjemahan subtitle tidak menghasilkan teks.'},
  android_subtitle_track_failure: {title:'Android: subtitle provider gagal dimuat',description:'Track subtitle tidak berhasil dimuat.'},
  android_wetv_video_failure: {title:'Android: video WeTV gagal diputar',description:'Pemutar WeTV melaporkan kegagalan.'},
  netshort_catalog_failure: {title:'NetShort: katalog tidak dapat dimuat',description:'Backend CINVO gagal mengambil atau memproses katalog publik NetShort.'},
});
const STAGES = new Set(['source','player','first_frame','web_page','quality','login']);
function providerReport(kind) {
  const match = /^provider_(wetv|shortmax|flickreels|reelshort|moboreels|sereal|netshort)_(catalog|detail|playback)_failure$/.exec(kind);
  if (!match) return null;
  return {title:`Backend: ${match[1]} ${match[2]} gagal`,description:`Backend CINVO mengalami kegagalan pada ${match[2]} provider ${match[1]}.`};
}
export async function reportServerFailure(kind, env, now = Date.now(), fetcher = fetch, timeoutMs = 8000, version = 'unknown', stage = undefined, aggregate = undefined) {
  const report = REPORTS[kind] || providerReport(kind);
  if (!report || !env?.LAPORAN_APP_KEY) return {sent:false,reason:'not_configured'};


  const safeVersion = typeof version === 'string' && /^[0-9]{1,4}(?:\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,20})?$/.test(version) ? version : 'unknown';
  const safeStage = kind.includes('video_failure') && STAGES.has(stage) ? stage : undefined;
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
