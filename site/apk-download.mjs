const APK_KEY = 'updates/stable-github/arm64-v8a/11.apk';
const FILENAME = 'CINVO-Beta-0.3.9-arm64.apk';

// Bind CINVO_APK_BUCKET to an R2 bucket and upload the reviewed beta at APK_KEY.
// No public URL or development credential is embedded in the application.
export async function apkDownload(request, env) {
  const noStore = {'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
  if (!['GET','HEAD'].includes(request.method)) return new Response('Method Not Allowed',{status:405,headers:{...noStore,Allow:'GET, HEAD'}});
  if (!env?.CINVO_APK_BUCKET) return new Response(request.method==='HEAD' ? null : 'Unduhan beta belum dikonfigurasi.',{status:503,headers:{...noStore,'Content-Type':'text/plain; charset=utf-8'}});
  try {
    const object = request.method==='HEAD' ? await env.CINVO_APK_BUCKET.head(APK_KEY) : await env.CINVO_APK_BUCKET.get(APK_KEY);
    if (!object) return new Response(request.method==='HEAD' ? null : 'APK beta belum tersedia.',{status:503,headers:{...noStore,'Content-Type':'text/plain; charset=utf-8'}});
    const headers = {'Content-Type':'application/vnd.android.package-archive','Content-Disposition':`attachment; filename="${FILENAME}"`,'Cache-Control':'public, max-age=300','X-Content-Type-Options':'nosniff'};
    if (Number.isSafeInteger(object.size) && object.size >= 0) headers['Content-Length']=String(object.size);
    return new Response(request.method==='HEAD' ? null : object.body,{status:200,headers});
  } catch {
    return new Response(request.method==='HEAD' ? null : 'Unduhan beta belum tersedia.',{status:503,headers:{...noStore,'Content-Type':'text/plain; charset=utf-8'}});
  }
}
