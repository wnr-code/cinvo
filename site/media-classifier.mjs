// Local bridge building block: identify media without storing URLs or bypassing access controls.
// A classification is not an authorization to fetch, proxy, or redistribute media.
const MIME = new Map([
  ['application/vnd.apple.mpegurl', 'hls'], ['application/x-mpegurl', 'hls'],
  ['audio/mpegurl', 'hls'], ['audio/x-mpegurl', 'hls'],
  ['application/dash+xml', 'dash'],
  ['video/mp4', 'mp4'], ['application/mp4', 'mp4'],
  ['video/webm', 'webm'], ['video/mp2t', 'mpegts']
]);
const EXT = new Map([['m3u8','hls'], ['mpd','dash'], ['mp4','mp4'], ['m4v','mp4'], ['webm','webm'], ['ts','mpegts']]);
const GENERIC = new Set(['', 'application/octet-stream', 'binary/octet-stream']);

export function classifyMedia({url, contentType = '', status = 200} = {}) {
  if (!Number.isInteger(status) || status < 200 || status >= 300) return {kind:'unavailable', basis:'http_status'};
  const mime = typeof contentType === 'string' ? contentType.split(';', 1)[0].trim().toLowerCase() : '';
  const direct = MIME.get(mime);
  if (direct) return {kind:direct, basis:'content_type'};
  // An error page or explicit non-media MIME must not become playable because its URL ends in .mp4.
  if (!GENERIC.has(mime)) return {kind:'unknown', basis:'content_type'};
  try {
    const parsed = new URL(url);
    if (!['https:', 'http:'].includes(parsed.protocol)) return {kind:'unknown', basis:'none'};
    const match = /\.([a-z0-9]+)$/i.exec(parsed.pathname);
    const kind = match && EXT.get(match[1].toLowerCase());
    if (kind) return {kind, basis:'extension'};
  } catch { /* Invalid or missing URL: leave unknown. */ }
  return {kind:'unknown', basis:'none'};
}
