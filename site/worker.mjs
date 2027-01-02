import { moderatorAccess } from "./moderator-access.mjs";
import { donorEntitlement } from "./donor-entitlement.mjs";
import { avatarModeration } from "./avatar-moderation.mjs";
import { avatarUpload, publicAvatar, removeApprovedAvatar, avatarStatus } from "./avatar.mjs";
import { badgeSummary } from "./profile-badges.mjs";
import { profile, publicProfile } from "./profile.mjs";
import { coinModeration } from "./coin-moderation.mjs";
import { coinAccount, createCoinOrder, coinOrderStatus, coinHistory, listCoinOrders } from "./coin.mjs";
import { leaveCheckout } from "./coin-checkout-choice.mjs";
import { coinComments } from "./coin-comments.mjs";
import { donationAccount, donationLeaderboard } from "./donation-ranking.mjs";
import { account } from "./account.mjs";
import { ratingPage } from "./rating-page.mjs";
import { ratings } from "./ratings.mjs";
import { appUpdate } from "./app-updates.mjs";
import { apkDownload } from "./apk-download.mjs";
import { trendingRecord, trendingList } from "./trending.mjs";
import { getProviderTrending } from "./provider-trending.mjs";
import page from "./landing-page.mjs";
import donationPage from "./donation-page.mjs";
import { donationMethods, createDonation, donationStatus } from "./donation.mjs";
import { donationAutoStatus } from "./donation-auto-status.mjs";
import { handlePaymentWebhook } from "./payment-webhook.mjs";
import { getNetshortCatalog } from "./netshort-catalog.mjs";
import { getNetshortDetail, getNetshortPlayback } from "./netshort-detail.mjs";
import { getReelshortCatalog } from "./reelshort-catalog.mjs";
import reelshortSnapshotId from "./reelshort-snapshot-id.mjs";
import reelshortSnapshotEn from "./reelshort-snapshot-en.mjs";
import { getReelshortDetail, getReelshortPlayback } from "./reelshort-detail.mjs";
import { handleReelshortParse } from "./reelshort-parse.mjs";
import { getMoboreelsCatalog } from "./moboreels-catalog.mjs";
import { getMoboreelsDetail, getMoboreelsPlayback } from "./moboreels-detail.mjs";
import { handleMoboreelsMedia } from "./moboreels-proxy.mjs";
import { getSerealCatalog } from "./sereal-catalog.mjs";
import { getSerealDetail, getSerealPlayback } from "./sereal-detail.mjs";
import { getShortmaxDetail } from "./shortmax-detail.mjs";
import { handleShortmaxProxy } from "./shortmax-proxy.mjs";
import { getFlickreelsDetail, getFlickreelsPlayback } from "./flickreels-detail.mjs";
import { clientReport } from "./client-report.mjs";
import { flushReportAggregates, flushOnTraffic, queueBackendReport } from "./report-aggregate.mjs";
import { archiveCatalog } from "./archive-catalog.mjs";
import { getPublicCatalog } from "./public-catalog.mjs";
import { mergeFlickreelsCatalog, flickreelsSnapshotFor } from "./flickreels-catalog.mjs";
import { mergeShortmaxCatalog, shortmaxSnapshotFor } from "./shortmax-catalog.mjs";
import { shortmaxSnapshotDetail } from "./shortmax-snapshot-detail.mjs";
import { getWeTVCatalog, getWeTVDetail, getWeTVExplore, getWeTVExplorePage } from "./wetv-catalog.mjs";
function queueProviderFailure(ctx, env, provider, operation, result) {
  const ignored = new Set(["invalid_path","invalid_filter","invalid_episode","episode_not_found","source_locked","access_unknown"]);
  if (!result?.error || ignored.has(result.error) || !env?.LAPORAN_APP_KEY || !ctx?.waitUntil) return;
  const event = `provider_${provider}_${operation}_failure`;
  ctx.waitUntil(queueBackendReport(env,event));
}

export default { async scheduled(controller,env,ctx) { ctx.waitUntil(flushReportAggregates(env)); }, async fetch(request, env, ctx) {
  const url = new URL(request.url);
  if (url.pathname === "/api/v1/coin/account") return coinAccount(request,env);
  if (url.pathname === "/api/v1/coin/history") return coinHistory(request,env);
  if (url.pathname === "/api/v1/coin/orders") return request.method === "GET" ? listCoinOrders(request,env) : createCoinOrder(request,env);
  if (url.pathname === "/api/v1/coin/orders/status") return coinOrderStatus(request,env);
  if (url.pathname === "/api/v1/coin/orders/leave") return leaveCheckout(request,env);
  if (url.pathname === "/api/v1/comments") return coinComments(request,env);
  if (url.pathname === "/api/v1/moderator/status") return moderatorAccess(request,env,"status");
  if (url.pathname === "/api/v1/moderator/comments") return moderatorAccess(request,env,"comments");
  if (url.pathname === "/api/v1/moderator/avatars") return moderatorAccess(request,env,"avatars");
  if (url.pathname === "/api/v1/moderator/avatars/preview") return moderatorAccess(request,env,"avatar-preview");
  if (url.pathname === "/api/v1/admin/comments") return coinModeration(request,env);
  if (url.pathname === "/api/v1/profile/me") return profile(request,env);
  if (url.pathname === "/api/v1/profile/avatar") return request.method === "GET" ? publicAvatar(request,env) : avatarUpload(request,env);
  if (url.pathname === "/api/v1/profile/avatar/approved") return removeApprovedAvatar(request,env);
  if (url.pathname === "/api/v1/profile/avatar/status") return avatarStatus(request,env);
  if (url.pathname === "/api/v1/admin/avatars") return avatarModeration(request,env);
  if (url.pathname === "/api/v1/admin/avatars/preview") return avatarModeration(request,env,true);
  if (url.pathname === "/api/v1/profile/public") return publicProfile(request,env);
  if (url.pathname === "/api/v1/profile/badges") return badgeSummary(request,env);
  if (url.pathname === "/api/v1/account/donor-entitlement") return donorEntitlement(request,env);
  if (url.pathname === "/api/v1/account/session") return account(request,env,ctx);
  if (url.pathname === "/api/v1/ratings/summary") return ratings(request,env,"summary");
  if (url.pathname === "/api/v1/ratings/me") return ratings(request,env,"me");
  const updateMatch=url.pathname.match(/^\/api\/v1\/updates\/android\/(stable|stable-github|beta-debug)\/arm64-v8a(?:\/([1-9][0-9]{0,9})\/apk)?$/);
  if(updateMatch) return appUpdate(request,env,updateMatch[1],updateMatch[2]);
  if (url.pathname === "/unduh/cinvo-beta-arm64.apk") return apkDownload(request, env);
  if ((url.pathname === "/" || url.pathname === "/api/v1/client-report" || url.pathname.startsWith("/api/v1/providers/")) && ctx?.waitUntil) ctx.waitUntil(flushOnTraffic(env));
  if (url.pathname === "/api/v1/trending/record") return trendingRecord(request,env,ctx);
  if (url.pathname === "/api/v1/trending") return trendingList(request,env,ctx);
  if (url.pathname === "/api/v1/client-report") return clientReport(request, env, ctx);
  if (url.pathname === "/api/zevo-pay/webhook") return handlePaymentWebhook(request, env);
  if (url.pathname === "/api/donasi/akun") return donationAccount(request, env);
  if (url.pathname === "/api/donasi/peringkat") return donationLeaderboard(request, env);
  if (url.pathname === "/api/donasi/metode") return donationMethods(request, env);
  if (url.pathname === "/api/donasi/buat") return createDonation(request, env);
  if (url.pathname === "/api/donasi/status") return donationStatus(request, env);
  if (url.pathname === "/api/donasi/auto-status") return donationAutoStatus(request, env);
  if (/^\/api\/v1\/providers\/(?:netshort|moboreels|flickreels|sereal)\/trending$/.test(url.pathname)) {
    if(request.method!=="GET")return new Response("Method Not Allowed",{status:405,headers:{Allow:"GET"}});
    const provider=url.pathname.split('/')[4],language=url.searchParams.get('lang')==='en'?'en':'id';
    const cache=globalThis.caches?.default,cacheKey=new Request(`https://cinvo.zevo.biz.id/api/v1/providers/${provider}/trending-cache-v2?lang=${language}`);
    if(cache){try{const hit=await cache.match(cacheKey);if(hit)return hit}catch{}}
    const result=await getProviderTrending(provider,language);
    const response=Response.json(result,{status:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=300"}});
    if(cache && !result.error && ctx?.waitUntil)ctx.waitUntil(cache.put(cacheKey,response.clone()).catch(()=>{}));
    return response;
  }
  if (url.pathname === "/api/v1/providers/wetv/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const language=url.searchParams.get('lang')==='en'?'en':'id';
    const cache=globalThis.caches?.default;
    const cacheKey=new Request(`https://cinvo.zevo.biz.id/api/v1/providers/wetv/cache-v4/catalog?lang=${language}`);
    if (cache) { try { const hit=await cache.match(cacheKey);if(hit) return hit; } catch {} }
    const result=await getWeTVCatalog(fetch,globalThis.HTMLRewriter,language);
    queueProviderFailure(ctx,env,"wetv","catalog",result);
    const response=Response.json(result,{status:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":result.catalogSource==="snapshot"?"public, max-age=300":"public, max-age=3600"}});
    if (cache && !result.error && ctx?.waitUntil) ctx.waitUntil(cache.put(cacheKey,response.clone()).catch(()=>{}));
    return response;
  }
  if (url.pathname === "/api/v1/providers/wetv/explore") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const channel=url.searchParams.get('channel')||'all',access=url.searchParams.get('access')||'free',language=url.searchParams.get('lang')==='en'?'en':'id';
    if(!['all','series','variety','movies','anime','documentary','children'].includes(channel) || !['all','vip','free'].includes(access)) return Response.json({provider:'wetv',error:'invalid_filter'},{status:400,headers:{"Cache-Control":"no-store"}});
    const cache=globalThis.caches?.default;
    const cacheKey=new Request(`https://cinvo.zevo.biz.id/api/v1/providers/wetv/explore-cache-v1?channel=${channel}&access=${access}&lang=${language}`);
    if(cache) { try { const hit=await cache.match(cacheKey);if(hit)return hit; } catch {} }
    const result=await getWeTVExplore(channel,access,language);
    queueProviderFailure(ctx,env,"wetv","catalog",result);
    const response=Response.json(result,{status:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=300"}});
    if(cache && !result.error && ctx?.waitUntil)ctx.waitUntil(cache.put(cacheKey,response.clone()).catch(()=>{}));
    return response;
  }
  if (url.pathname === "/api/v1/providers/wetv/explore-page") {
    if (request.method !== "GET") return new Response("Method Not Allowed",{status:405,headers:{Allow:"GET"}});
    const channel=url.searchParams.get('channel')||'all',access=url.searchParams.get('access')||'all',language=url.searchParams.get('lang')==='en'?'en':'id';
    const raw=url.searchParams.get('offset')||'0';
    if(!/^(0|[1-9][0-9]{0,4})$/.test(raw)) return Response.json({provider:'wetv',error:'invalid_filter'},{status:400,headers:{"Cache-Control":"no-store"}});
    const offset=Number(raw);
    if(!['all','series','variety','movies','anime','documentary','children'].includes(channel) || !['all','vip','free'].includes(access) || offset>99990 || offset%30!==0) return Response.json({provider:'wetv',error:'invalid_filter'},{status:400,headers:{"Cache-Control":"no-store"}});
    const cache=globalThis.caches?.default,cacheKey=new Request(`https://cinvo.zevo.biz.id/api/v1/providers/wetv/explore-page-cache-v1?channel=${channel}&access=${access}&lang=${language}&offset=${offset}`);
    if(cache) {try {const hit=await cache.match(cacheKey);if(hit)return hit;}catch{}}
    const result=await getWeTVExplorePage(channel,access,language,offset);
    queueProviderFailure(ctx,env,"wetv","catalog",result);
    const response=Response.json(result,{status:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=300"}});
    if(cache && !result.error && ctx?.waitUntil)ctx.waitUntil(cache.put(cacheKey,response.clone()).catch(()=>{}));
    return response;
  }
  if (url.pathname === "/api/v1/providers/wetv/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result=await getWeTVDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"wetv","detail",result);
    return Response.json(result,{status:result.error==='invalid_path'?400:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/internet-archive/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    return Response.json(archiveCatalog,{headers:{"Cache-Control":"public, max-age=300"}});
  }
  if (["/api/v1/providers/shortmax/catalog", "/api/v1/providers/flickreels/catalog"].includes(url.pathname)) {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const provider = url.pathname.split("/")[4];
    const language=url.searchParams.get('lang')==='en'?'en':'id';
    const upstream = await getPublicCatalog(provider,fetch,globalThis.HTMLRewriter,language);
    queueProviderFailure(ctx,env,provider,"catalog",upstream);
    const result = provider === 'flickreels' ? mergeFlickreelsCatalog(upstream,flickreelsSnapshotFor(language),language) : mergeShortmaxCatalog(upstream,shortmaxSnapshotFor(language),language);
    return Response.json(result,{status:result.error ? 503 : 200,headers:{"Cache-Control":result.error ? "no-store" : "public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/flickreels/playback") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const raw=url.searchParams.get('episode');
    const number=typeof raw==='string' && /^[1-9][0-9]{0,3}$/.test(raw) ? Number(raw) : NaN;
    const result=await getFlickreelsPlayback(url.searchParams.get('path'),number);
    queueProviderFailure(ctx,env,"flickreels","playback",result);
    const status=result.error==='invalid_path'||result.error==='invalid_episode'?400:result.error==='episode_not_found'?404:result.error==='source_locked'||result.error==='access_unknown'?403:result.error?503:200;
    return Response.json(result,{status,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/flickreels/poster") {
    if(request.method!=="GET")return new Response("Method Not Allowed",{status:405,headers:{Allow:"GET"}});
    const path=url.searchParams.get('path')||'';
    if(!/^\/(?:id\/)?playlist\/[a-z0-9-]{1,200}\/[0-9]{1,30}\/episode-1\/?$/i.test(path)) return Response.json({error:'invalid_path'},{status:400,headers:{"Cache-Control":"no-store"}});
    const cache=globalThis.caches?.default,keyUrl=new URL('https://cinvo.zevo.biz.id/_flickreels-poster-v1');keyUrl.searchParams.set('path',path);const key=new Request(keyUrl);
    if(cache){try{const hit=await cache.match(key);if(hit)return hit}catch{}}
    const result=await getFlickreelsDetail(path);
    if(result.error || !result.coverUrl)return Response.json({error:result.error||'poster_unavailable'},{status:503,headers:{"Cache-Control":"no-store"}});
    const response=Response.json({provider:'flickreels',originalId:result.originalId,coverUrl:result.coverUrl},{headers:{"Cache-Control":"public, max-age=86400"}});
    if(cache && ctx?.waitUntil)ctx.waitUntil(cache.put(key,response.clone()).catch(()=>{}));
    return response;
  }
  if (url.pathname === "/api/v1/providers/flickreels/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result=await getFlickreelsDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"flickreels","detail",result);
    if(result.playback)delete result.playback;
    return Response.json(result,{status:result.error==='invalid_path'?400:result.error?503:200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/shortmax/proxy-v1.m3u8" || url.pathname === "/api/v1/providers/shortmax/segment") {
    const response = await handleShortmaxProxy(request);
    if (!response.ok) queueProviderFailure(ctx,env,"shortmax","playback",{error:`upstream_http_${response.status}`,upstreamStatus:response.status});
    return response;
  }
  if (url.pathname === "/api/v1/providers/shortmax/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const path=url.searchParams.get('path');
    const live=await getShortmaxDetail(path);
    queueProviderFailure(ctx,env,"shortmax","detail",live);
    const result=live.error && live.error!=='invalid_path' ? (shortmaxSnapshotDetail(path)||live) : live;
    return Response.json(result,{status:result.error === 'invalid_path' ? 400 : result.error ? 503 : 200,headers:{"Cache-Control":result.error || result.catalogSource==='snapshot' ? "no-store" : "public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/reelshort/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const language=url.searchParams.get('lang')==='id'?'id':'en';
    const live = await getReelshortCatalog(fetch, globalThis.HTMLRewriter, language);
    queueProviderFailure(ctx,env,"reelshort","catalog",live);

    const result = live.error ? {provider:'reelshort',items:language==='id'?reelshortSnapshotId:reelshortSnapshotEn,catalogSource:'snapshot',fallbackReason:live.error,...(live.upstreamStatus?{upstreamStatus:live.upstreamStatus}:{}),notice:language==='id'?'Katalog cadangan; detail dan video dapat belum tersedia.':'Fallback catalog; details and video may be unavailable.'} : {...live,catalogSource:'live'};
    return Response.json(result, {headers:{"Cache-Control":live.error ? "no-store" : "public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/reelshort/playback") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const raw=url.searchParams.get('episode');
    const number=typeof raw==='string' && /^[1-9][0-9]{0,4}$/.test(raw) ? Number(raw) : NaN;
    const result=await getReelshortPlayback(url.searchParams.get('path'),number);
    queueProviderFailure(ctx,env,"reelshort","playback",result);
    const status=result.error==='invalid_path'||result.error==='invalid_episode'?400:result.error==='episode_not_found'?404:result.error==='source_locked'||result.error==='access_unknown'?403:result.error?503:200;
    return Response.json(result,{status,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/reelshort/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result=await getReelshortDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"reelshort","detail",result);
    return Response.json(result,{status:result.error === 'invalid_path' ? 400 : result.error ? 503 : 200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/reelshort/parse") {
    const response = await handleReelshortParse(request);
    if (!response.ok) queueProviderFailure(ctx,env,"reelshort","playback",{error:`parse_http_${response.status}`,upstreamStatus:response.status});
    return response;
  }
  if (url.pathname === "/api/v1/providers/moboreels/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const language=url.searchParams.get('lang')==='id'?'id':'en';
    const result = await getMoboreelsCatalog(fetch, globalThis.HTMLRewriter, language);
    queueProviderFailure(ctx,env,"moboreels","catalog",result);
    return Response.json(result, {status:result.error ? 503 : 200, headers:{"Cache-Control":result.error ? "no-store" : "public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/moboreels/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result=await getMoboreelsDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"moboreels","detail",result);
    return Response.json(result,{status:result.error === 'invalid_path' ? 400 : result.error ? 503 : 200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/moboreels/playback") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const raw=url.searchParams.get('episode');
    const number=typeof raw==='string' && /^[1-9][0-9]{0,4}$/.test(raw) ? Number(raw) : NaN;
    const path=url.searchParams.get('path');
    const result=await getMoboreelsPlayback(path,number);
    queueProviderFailure(ctx,env,"moboreels","playback",result);
    if (!result.error) {


      const relay=new URL(request.url).origin+'/api/v1/providers/moboreels/media?path='+encodeURIComponent(path)+'&episode='+number;
      result.url=relay;
    }
    const status=result.error==='invalid_path'||result.error==='invalid_episode'?400:result.error==='episode_not_found'?404:result.error==='source_locked'||result.error==='access_unknown'?403:result.error?503:200;
    return Response.json(result,{status,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/moboreels/media") {
    const response = await handleMoboreelsMedia(request);
    if (!response.ok) queueProviderFailure(ctx,env,"moboreels","playback",{error:`media_http_${response.status}`,upstreamStatus:response.status});
    return response;
  }
  if (url.pathname === "/api/v1/providers/sereal/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result = await getSerealCatalog(fetch);
    queueProviderFailure(ctx,env,"sereal","catalog",result);
    return Response.json(result, {status:result.error ? 503 : 200, headers:{"Cache-Control":result.error ? "no-store" : "public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/sereal/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result=await getSerealDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"sereal","detail",result);
    return Response.json(result,{status:result.error === 'invalid_path' ? 400 : result.error ? 503 : 200,headers:{"Cache-Control":result.error?"no-store":"public, max-age=120"}});
  }
  if (url.pathname === "/api/v1/providers/sereal/playback") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const raw=url.searchParams.get('episode');
    const number=typeof raw==='string' && /^[1-9][0-9]{0,4}$/.test(raw) ? Number(raw) : NaN;
    const result=await getSerealPlayback(url.searchParams.get('path'),number);
    queueProviderFailure(ctx,env,"sereal","playback",result);
    const status=result.error==='invalid_path'||result.error==='invalid_episode'?400:result.error==='episode_not_found'?404:result.error==='source_locked'||result.error==='access_unknown'?403:result.error?503:200;
    return Response.json(result,{status,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/netshort/playback") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const raw=url.searchParams.get('episode');
    const number=typeof raw==='string' && /^[1-9][0-9]{0,3}$/.test(raw) ? Number(raw) : NaN;
    const result=await getNetshortPlayback(url.searchParams.get('path'),number);
    queueProviderFailure(ctx,env,"netshort","playback",result);
    const status=result.error==='invalid_path'||result.error==='invalid_episode'?400:result.error==='episode_not_found'?404:result.error==='source_locked'||result.error==='access_unknown'?403:result.error?503:200;
    return Response.json(result,{status,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/netshort/detail") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const result = await getNetshortDetail(url.searchParams.get('path'));
    queueProviderFailure(ctx,env,"netshort","detail",result);
    return Response.json(result,{status:result.error === 'invalid_path' ? 400 : result.error ? 503 : 200,headers:{"Cache-Control":"no-store"}});
  }
  if (url.pathname === "/api/v1/providers/netshort/catalog") {
    if (request.method !== "GET") return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET"}});
    const language=url.searchParams.get('lang')==='en'?'en':'id';
    const result = await getNetshortCatalog(fetch,globalThis.HTMLRewriter,language);
    queueProviderFailure(ctx,env,"netshort","catalog",result);
    return Response.json(result, {status:result.error ? 503 : 200, headers:{"Cache-Control":result.error ? "no-store" : "public, max-age=120"}});
  }
  if (!["GET", "HEAD"].includes(request.method)) return new Response("Method Not Allowed", {status:405,headers:{Allow:"GET, HEAD"}});
  const headers={"X-Content-Type-Options":"nosniff", "Referrer-Policy":"strict-origin-when-cross-origin"};
  if (url.pathname === "/donasi") return new Response(request.method === "HEAD" ? null : donationPage, {headers:{...headers,"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store","Content-Security-Policy":"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src data:; base-uri 'none'; form-action 'none'; frame-ancestors 'self'"}});
  if (url.pathname === "/watch" || url.pathname === "/player") return new Response(null, {status:302,headers:{...headers,"Location":"/","Cache-Control":"no-store"}});
  if (url.pathname === "/api/v1/catalog") return new Response(request.method === "HEAD" ? null : JSON.stringify({error:"demo_catalog_retired"}), {status:410,headers:{...headers,"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store"}});
  if (url.pathname !== "/") return new Response("Not Found", {status:404,headers});
  let ratingSummary=null;
  try {const response=await ratings(new Request("https://cinvo.zevo.biz.id/api/v1/ratings/summary"),env,"summary");if(response.ok)ratingSummary=await response.json()} catch {}
  const renderedPage=ratingPage(page,ratingSummary);
  return new Response(request.method === "HEAD" ? null : renderedPage, {headers:{...headers,"Content-Type":"text/html; charset=utf-8","Cache-Control":"public, max-age=60"}});
} };
