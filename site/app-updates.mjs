const LIMIT = 250_000_000;
const channels = new Set(['stable','stable-github','beta-debug']);
const headers = {'X-Content-Type-Options':'nosniff','Cache-Control':'no-store'};
function unavailable() { return Response.json({available:false},{headers}); }
function validVersion(v) {
 return v && typeof v==='object' && !Array.isArray(v) && v.enabled===true && Number.isSafeInteger(v.versionCode) && v.versionCode>0 && v.versionCode<=2100000000 && typeof v.versionName==='string' && /^[0-9]{1,4}(?:\.[0-9]{1,4}){1,3}(?:[-+][a-z0-9.-]{1,20})?$/i.test(v.versionName) && typeof v.sha256==='string' && /^[a-f0-9]{64}$/.test(v.sha256) && Number.isSafeInteger(v.size) && v.size>0 && v.size<=LIMIT && typeof v.notes==='string' && v.notes.length<=500 && !/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/.test(v.notes);
}
export async function appUpdate(request,env,channel,version) {
 if(!['GET','HEAD'].includes(request.method))return new Response(null,{status:405,headers:{...headers,Allow:'GET, HEAD'}});
 if(!channels.has(channel)||!env?.CINVO_APK_BUCKET)return unavailable();
 try {
  if(version!==undefined) {
   if(!/^[1-9][0-9]{0,9}$/.test(version)||Number(version)>2100000000)return new Response(null,{status:404,headers});
   const key=`updates/${channel}/arm64-v8a/${version}.apk`;
   const obj=request.method==='HEAD'?await env.CINVO_APK_BUCKET.head(key):await env.CINVO_APK_BUCKET.get(key);
   if(!obj || !Number.isSafeInteger(obj.size)||obj.size<=0||obj.size>LIMIT)return new Response(null,{status:404,headers});
   return new Response(request.method==='HEAD'?null:obj.body,{headers:{...headers,'Content-Type':'application/vnd.android.package-archive','Content-Length':String(obj.size),'Content-Disposition':'attachment; filename="CINVO-update.apk"'}});
  }
  const obj=await env.CINVO_APK_BUCKET.get(`updates/${channel}/arm64-v8a/latest.json`);
  if(!obj || obj.size>4096)return unavailable();
  const v=JSON.parse(await obj.text());if(!validVersion(v))return unavailable();
  const data={available:true,policyReady:true,versionCode:v.versionCode,versionName:v.versionName,sha256:v.sha256,size:v.size,notes:v.notes,required:v.required===true,downloadPath:`/api/v1/updates/android/${channel}/arm64-v8a/${v.versionCode}/apk`};
  if(request.method==='HEAD')return new Response(null,{headers:{...headers,'Content-Type':'application/json; charset=utf-8'}});
  return Response.json(data,{headers});
 }catch{return unavailable()}
}
