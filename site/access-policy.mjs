// Pure policy only: callers must obtain user, entitlement and unlock state from
// authenticated, trusted server-side storage. Never trust values from an APK.
const WAIT_MS = 30_000;
export function episodeAccess({ now, premiumUntil, unlockedAt, availableAtSource }) {
  if (!Number.isSafeInteger(now) || now < 0) throw new TypeError('Invalid server time');
  if (availableAtSource !== true) return { allowed: false, reason: 'source_unavailable' };
  if (premiumUntil != null && (!Number.isSafeInteger(premiumUntil) || premiumUntil < 0)) throw new TypeError('Invalid premium expiry');
  if (premiumUntil != null && premiumUntil > now) return { allowed: true, reason: 'premium' };
  if (unlockedAt == null) return { allowed: false, reason: 'wait_required', waitMs: WAIT_MS };
  if (!Number.isSafeInteger(unlockedAt) || unlockedAt < 0 || unlockedAt > now) throw new TypeError('Invalid wait start');
  const waitMs = Math.max(0, WAIT_MS - (now - unlockedAt));
  return waitMs ? { allowed: false, reason: 'waiting', waitMs } : { allowed: true, reason: 'wait_completed' };
}
