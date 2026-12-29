// Parser for ReelShort's public Next.js page data. No account, paywall or DRM handling.
const MAX_HTML = 2_000_000;
const BOOK = /^[0-9a-f]{24}$/i;
const CHAPTER = /^[a-z0-9]{5,40}$/i;
function dataFromHtml(html) {
  if (typeof html !== 'string' || html.length > MAX_HTML) return null;
  const match = html.match(/<script\b(?=[^>]*\bid=["']__NEXT_DATA__["'])[^>]*>([\s\S]*?)<\/script\s*>/i);
  if (!match) return null;
  try { return JSON.parse(match[1])?.props?.pageProps?.data ?? null; } catch { return null; }
}
export function parseReelshortDetail(html, bookId) {
  if (typeof bookId !== 'string' || !BOOK.test(bookId)) return {error:'invalid_book'};
  const d = dataFromHtml(html);
  if (!d || d.book_id !== bookId || typeof d.book_title !== 'string' || !Array.isArray(d.online_base)) return {error:'provider_empty_or_changed'};
  const seen = new Set(), episodes = [];
  for (const ep of d.online_base) {
    if (!CHAPTER.test(ep?.chapter_id ?? '') || !Number.isSafeInteger(ep.serial_number) || ep.serial_number < 1 || seen.has(ep.chapter_id)) continue;
    seen.add(ep.chapter_id);
    // paid_start is retained as source metadata; its exact semantics are not inferred.
    episodes.push({number:ep.serial_number, chapterId:ep.chapter_id, locked:null});
  }
  return {provider:'reelshort', originalId:bookId, title:d.book_title.trim().slice(0,240), paidStart:Number.isSafeInteger(d.paid_start) ? d.paid_start : null, episodes};
}
export function parseReelshortEpisode(html, {bookId, chapterId, number} = {}) {
  if (typeof bookId !== 'string' || !BOOK.test(bookId) || typeof chapterId !== 'string' || !CHAPTER.test(chapterId) || !Number.isSafeInteger(number) || number < 1) return {error:'invalid_episode'};
  const d=dataFromHtml(html);
  if (!d || d.book_id !== bookId || d.chapter_id !== chapterId || d.serial_number !== number) return {error:'provider_identity_mismatch'};
  let video;
  try {
    video = new URL(d.video_url);
    if (video.protocol !== 'https:' || video.hostname !== 'v-mps.crazymaplestudios.com' || video.username || video.password || video.port) throw new Error('invalid');
  } catch { return {error:'video_unavailable'}; }
  return {provider:'reelshort', originalId:bookId, chapterId, number, videoUrl:video.href, duration:Number.isFinite(d.duration) && d.duration >= 0 ? d.duration : null, access:'unknown'};
}
