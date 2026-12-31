
import { decodeEntities } from './netshort-catalog.mjs';
const MAX_HTML = 2_000_000;
const BOOK = /^[0-9a-f]{24}$/i;
const CHAPTER = /^[a-z0-9]{5,40}$/i;
function dataFromHtml(html) {
  if (typeof html !== 'string' || html.length > MAX_HTML) return null;
  const match = html.match(/<script\b(?=[^>]*\bid=["']__NEXT_DATA__["'])[^>]*>([\s\S]*?)<\/script\s*>/i);
  if (!match) return null;
  try { return JSON.parse(match[1])?.props?.pageProps?.data ?? null; } catch { return null; }
}
function chapterAccess(source, serial) {
  if (source?.is_lock === 1) return 'paid';
  if (source?.is_paid === 0) return 'free';
  if (Number.isSafeInteger(source?.paid_start) && source.paid_start >= 1) return serial >= source.paid_start ? 'paid' : 'free';
  return 'unknown';
}
export function parseReelshortDetail(html, bookId) {
  if (typeof bookId !== 'string' || !BOOK.test(bookId)) return {error:'invalid_book'};
  const d = dataFromHtml(html);
  if (!d || d.book_id !== bookId || typeof d.book_title !== 'string' || !Array.isArray(d.online_base)) return {error:'provider_empty_or_changed'};
  const seen = new Set(), numbers = new Set(), episodes = [];
  for (const ep of d.online_base) {
    if (!CHAPTER.test(ep?.chapter_id ?? '') || !Number.isSafeInteger(ep.serial_number) || ep.serial_number < 1 || seen.has(ep.chapter_id) || numbers.has(ep.serial_number)) continue;
    seen.add(ep.chapter_id);numbers.add(ep.serial_number);
    const access = ep.is_lock === 1 ? 'paid' : chapterAccess(d, ep.serial_number);
    episodes.push({number:ep.serial_number, chapterId:ep.chapter_id, locked:access === 'paid' ? true : access === 'free' ? false : null});
  }
  if (!episodes.length) return {error:'provider_empty_or_changed'};
  episodes.sort((a,b)=>a.number-b.number);
  const declared=Number.isSafeInteger(d.total) && d.total>=1 && d.total<=10000 ? d.total : null;
  const episodesComplete=episodes.every((episode,index)=>episode.number===index+1) && (declared===null || episodes.length>=declared);
  const synopsis = typeof d.special_desc === 'string' ? decodeEntities(d.special_desc.replace(/<[^>]*>/g, ' ')).replace(/\s+/g, ' ').trim().slice(0, 4000) : '';
  return {provider:'reelshort', originalId:bookId, title:d.book_title.trim().slice(0,240), synopsis, paidStart:Number.isSafeInteger(d.paid_start) ? d.paid_start : null, episodes, episodesComplete};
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
  const suffix = video.pathname.toLowerCase();
  const format = suffix.endsWith('.m3u8') ? 'hls' : suffix.endsWith('.mp4') ? 'mp4' : 'unknown';
  return {provider:'reelshort', originalId:bookId, chapterId, number, videoUrl:video.href, duration:Number.isFinite(d.duration) && d.duration >= 0 ? d.duration : null, access:chapterAccess(d, d.serial_number), format};
}
