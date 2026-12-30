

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
  android_caption_speech_model_failure: {title:'Android: model pengenalan ucapan gagal dimuat',description:'Model pengenalan ucapan offline untuk subtitle otomatis gagal diunduh atau disiapkan.'},
  android_caption_speech_recognition_failure: {title:'Android: pengenalan ucapan subtitle gagal',description:'Pemrosesan audio untuk menghasilkan teks subtitle otomatis mengalami kegagalan.'},
  android_caption_translation_model_failure: {title:'Android: model terjemahan subtitle gagal dimuat',description:'Model terjemahan offline untuk subtitle otomatis gagal diunduh atau disiapkan.'},
  android_caption_translation_inference_failure: {title:'Android: proses terjemahan subtitle gagal',description:'Teks hasil pengenalan ucapan gagal diterjemahkan ke Bahasa Indonesia.'},
  android_caption_translation_empty_result: {title:'Android: hasil terjemahan subtitle kosong',description:'Proses terjemahan subtitle selesai tanpa menghasilkan teks yang dapat ditampilkan.'},
  android_subtitle_track_failure: {title:'Android: subtitle provider gagal dimuat',description:'Provider menyediakan subtitle tetapi track subtitle tidak berhasil dimuat oleh pemutar CINVO.'},
  netshort_catalog_failure: {title:'NetShort: katalog tidak dapat dimuat',description:'Backend CINVO gagal mengambil atau memproses katalog publik NetShort.'},
});
function providerReport(kind) {
  const match = /^provider_(wetv|shortmax|flickreels|reelshort|moboreels|sereal|netshort)_(catalog|detail|playback)_failure$/.exec(kind);
  if (!match) return null;
  const provider = match[1];
  const operation = match[2];
  const names = {wetv:'WeTV',shortmax:'ShortMax',flickreels:'FlickReels',reelshort:'ReelShort',moboreels:'MoboReels',sereal:'Sereal+',netshort:'NetShort'};
  return {title:`Backend: ${names[provider]} ${operation} gagal`,description:`Backend CINVO mengalami kegagalan pada operasi ${operation} provider ${names[provider]}.`};
}
export async function reportServerFailure(kind, env, fetcher = fetch, timeoutMs = 8000, diagnostic = {}) {
  const report = REPORTS[kind] || providerReport(kind);
  if (!report || !env?.LAPORAN_APP_KEY) return {sent:false,reason:'not_configured'};


  try {
    const response = await fetcher('https://bug.zevo.biz.id/api/v1/report', {
      method:'POST', redirect:'manual',
      headers:{'content-type':'application/json','x-app-id':'cinvo','x-app-key':env.LAPORAN_APP_KEY,'idempotency-key':`cinvo-${kind}`},
      body:JSON.stringify({type:kind==='android_crash'?'crash':'error',title:report.title,description:report.description,app_version:diagnostic.app_version || (kind.startsWith('android_')?'unknown':'backend'),platform:kind.startsWith('android_')?'android':'cloudflare-worker',metadata:{category:kind,...(Object.keys(diagnostic).length?{diagnostic}: {})}}),
      signal:AbortSignal.timeout(timeoutMs),
    });
    return {sent:response.ok};
  } catch { return {sent:false,reason:'relay_unavailable'}; }
}
