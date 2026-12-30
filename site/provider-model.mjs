// Provider-scoped identities prevent collisions between unrelated titles and episodes.
export const PROVIDERS = Object.freeze([
  'dramabox', 'dramanova', 'flickreels', 'freereels', 'goodshort',
  'melolo', 'moboreels', 'netshort', 'pinedrama', 'reelshort',
  'sereal', 'shortmax'
]);

function nonempty(value, name) {
  if (typeof value !== 'string' || !value.trim()) throw new TypeError(`${name} must be a nonempty string`);
  return value;
}
export function contentKey(provider, originalId) {
  if (!PROVIDERS.includes(provider)) throw new TypeError('Unknown provider');
  return `${provider}:${encodeURIComponent(nonempty(originalId, 'originalId'))}`;
}
export function normalizeTitle(provider, record) {
  if (!record || typeof record !== 'object') throw new TypeError('record is required');
  const originalId = nonempty(record.originalId, 'originalId');
  const title = nonempty(record.title, 'title');
  return { provider, originalId, key: contentKey(provider, originalId), title };
}
export function distinctTitles(records) {
  const seen = new Set();
  return records.filter(record => {
    const key = contentKey(record.provider, record.originalId);
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}
