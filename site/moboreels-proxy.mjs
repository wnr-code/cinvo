// Relay for MoboReels media. The source CDN authorizes requests by Referer
// (the signed URL's whref allowlist includes www.moboreels.com), which browsers
// and ExoPlayer cannot send cross-origin — the worker sends it and streams the
// bytes through untouched. Only episodes the source marks free are relayed.
import { getMoboreelsPlayback } from './moboreels-detail.mjs';

const REFERER = 'https://www.moboreels.com/';

export async function handleMoboreelsMedia(request, fetcher=fetch) {
  if (request.method !== 'GET') return new Response('Method Not Allowed', {status:405, headers:{Allow:'GET'}});
  const req = new URL(request.url);
  const path = req.searchParams.get('path');
  const raw = req.searchParams.get('episode');
  const number = typeof raw === 'string' && /^[1-9][0-9]{0,4}$/.test(raw) ? Number(raw) : NaN;
  if (typeof path !== 'string' || !Number.isSafeInteger(number)) return new Response('Invalid request', {status:400, headers:{'Cache-Control':'no-store'}});
  const result = await getMoboreelsPlayback(path, number, fetcher);
  if (result.error) {
    const status = result.error === 'invalid_path' || result.error === 'invalid_episode' ? 400 : result.error === 'episode_not_found' ? 404 : result.error === 'source_locked' || result.error === 'access_unknown' ? 403 : 503;
    return new Response('Unavailable', {status, headers:{'Cache-Control':'no-store'}});
  }
  let target;
  try {
    target = new URL(result.url);
    if (target.protocol !== 'https:' || !/\.cdreader\.com$/.test(target.hostname) || target.username || target.password || target.port) throw Error('invalid');
  } catch { return new Response('Unavailable', {status:503, headers:{'Cache-Control':'no-store'}}); }
  const headers = {Referer: REFERER};
  const range = request.headers.get('Range');
  if (range && /^bytes=[0-9]+-[0-9]*$/.test(range)) headers.Range = range;
  const controller = new AbortController(), timer = setTimeout(() => controller.abort(), 30000);
  try {
    const upstream = await fetcher(target.href, {headers, redirect:'manual', signal: controller.signal});
    if (!upstream.ok || !upstream.body) return new Response('Source unavailable', {status:503, headers:{'Cache-Control':'no-store'}});
    const out = {'Content-Type': upstream.headers.get('content-type') || 'video/mp4', 'Cache-Control':'no-store', 'X-Content-Type-Options':'nosniff'};
    for (const key of ['content-range','content-length','accept-ranges','etag']) { const v = upstream.headers.get(key); if (v) out[key] = v; }
    return new Response(upstream.body, {status: upstream.status, headers: out});
  } catch { return new Response('Source unavailable', {status:503, headers:{'Cache-Control':'no-store'}}); }
  finally { clearTimeout(timer); }
}
