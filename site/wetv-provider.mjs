const ORIGIN = 'https://wetv.vip';
const MAX_TITLE_LENGTH = 240;
const MAX_EPISODES = 1000;

function nonempty(value, name) {
  if (typeof value !== 'string' || !value.trim()) throw new TypeError(`${name} must be a nonempty string`);
  return value.trim();
}

export function normalizeWeTVUrl(value) {
  const raw = nonempty(value, 'url');
  const url = new URL(raw, ORIGIN);
  if (url.protocol !== 'https:' || url.hostname !== 'wetv.vip' || url.port || url.username || url.password) {
    throw new TypeError('URL must belong to the official WeTV website');
  }
  return url.href;
}

export function normalizeWeTVTitle(record) {
  if (!record || typeof record !== 'object') throw new TypeError('record is required');
  const originalId = nonempty(String(record.originalId ?? ''), 'originalId');
  const title = nonempty(record.title, 'title');
  if (title.length > MAX_TITLE_LENGTH) throw new TypeError('title is too long');
  const officialUrl = normalizeWeTVUrl(record.officialUrl);
  const synopsis = typeof record.synopsis === 'string' ? record.synopsis.slice(0, 4000) : '';
  const coverUrl = record.coverUrl ? normalizeWeTVUrl(record.coverUrl) : null;
  return {
    provider: 'wetv',
    originalId,
    key: `wetv:${encodeURIComponent(originalId)}`,
    title,
    synopsis,
    officialUrl,
    ...(coverUrl ? {coverUrl} : {})
  };
}

export function normalizeWeTVEpisodes(items) {
  if (!Array.isArray(items)) throw new TypeError('episodes must be an array');
  const seen = new Set();
  return items.slice(0, MAX_EPISODES).flatMap(item => {
    const originalId = String(item?.originalId ?? '').trim();
    const number = item?.number;
    if (!originalId || !Number.isSafeInteger(number) || number < 1 || seen.has(originalId)) return [];
    seen.add(originalId);
    return [{
      originalId,
      number,
      title: typeof item.title === 'string' ? item.title.slice(0, MAX_TITLE_LENGTH) : `Episode ${number}`,
      locked: typeof item.locked === 'boolean' ? item.locked : null
    }];
  }).sort((a, b) => a.number - b.number);
}

export function getWeTVPlaybackTarget(title, episode = null) {
  const normalized = normalizeWeTVTitle(title);
  return {
    provider: 'wetv',
    mode: 'official_external',
    url: normalized.officialUrl,
    episodeId: episode && typeof episode.originalId === 'string' ? episode.originalId : null,
    mediaUri: null,
    requiresOfficialPlaybackIntegration: true
  };
}

export const WETV_PROVIDER = Object.freeze({
  id: 'wetv',
  name: 'WeTV',
  origin: ORIGIN,
  website: 'https://wetv.vip/id',
  playback: 'official_external'
});
