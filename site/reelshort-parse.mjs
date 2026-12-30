// Parses ReelShort pages fetched by the client device. The worker never contacts
// reelshort.com here; it validates and parses what the client supplies using the
// same parsers, identity checks and paid-boundary rules as the live routes.
import { parseReelshortDetail } from './reelshort-reference.mjs';
import { parseReelshortHome } from './reelshort-catalog.mjs';

const ORIGIN = 'https://www.reelshort.com';
const MAX_HTML = 2_000_000;
const MAX_BODY = 2_200_000;
const BOOK_PATH = /^\/(id\/)?movie\/([0-9a-f]{24})\/?$/i;
const HOME_PATH = /^\/(id\/)?\/?$/;
const NEXT_DATA = /<script\b(?=[^>]*\bid=["']__NEXT_DATA__["'])[^>]*>([\s\S]*?)<\/script\s*>/i;

const HEADERS = {'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
function statusFor(error) {
  if (error === 'invalid_request' || error === 'invalid_path' || error === 'invalid_episode' || error === 'invalid_book') return 400;
  if (error === 'request_too_large') return 413;
  if (error === 'episode_not_found') return 404;
  if (error === 'source_locked' || error === 'access_unknown') return 403;
  return 503;
}
function reply(result, status) {
  return Response.json(result, {status: status ?? (result?.error ? statusFor(result.error) : 200), headers: HEADERS});
}

export async function handleReelshortParse(request) {
  if (request.method !== 'POST') return reply({error:'method_not_allowed'}, 405);
  if (!/^application\/json(?:\s*;|$)/i.test(request.headers.get('content-type') || '')) return reply({error:'invalid_request'}, 415);
  if (Number(request.headers.get('content-length') || 0) > MAX_BODY) return reply({error:'request_too_large'}, 413);
  let body;
  try { body = await request.json(); } catch { return reply({error:'invalid_request'}, 400); }
  if (!body || typeof body !== 'object' || Array.isArray(body)) return reply({error:'invalid_request'}, 400);
  const {kind, path, html} = body;
  if (kind !== 'book' && kind !== 'episode' && kind !== 'home') return reply({error:'invalid_request'}, 400);
  if (typeof path !== 'string' || path.length > 120) return reply({error:'invalid_request'}, 400);
  if (typeof html !== 'string') return reply({error:'invalid_request'}, 400);
  if (html.length > MAX_HTML) return reply({error:'request_too_large'}, 413);
  if (kind === 'book') {
    const m = BOOK_PATH.exec(path);
    if (!m) return reply({error:'invalid_path'}, 400);
    const parsed = parseReelshortDetail(html, m[2]);
    if (parsed.error) return reply(parsed);
    // The source chapter id is the episode identity clients already validate.
    parsed.episodes = parsed.episodes.map(({number, chapterId}) => ({originalId:chapterId, number, locked:null}));
    return reply(parsed);
  }
  // Client-provided HTML cannot establish the source's access decision.
  if (kind === 'episode') return reply({error:'access_unknown'}, 403);
  if (!HOME_PATH.test(path)) return reply({error:'invalid_path'}, 400);
  const match = html.match(NEXT_DATA);
  if (!match) return reply({error:'provider_empty_or_changed'});
  const parsed = parseReelshortHome(match[1]);
  if (parsed.error) return reply(parsed);
  // Clients open a title through its source page path; keep the locale segment.
  const prefix = path.startsWith('/id') ? '/id' : '';
  parsed.items = parsed.items.map(item => ({...item, sourceUrl: ORIGIN + prefix + '/movie/' + item.originalId}));
  return reply(parsed);
}
