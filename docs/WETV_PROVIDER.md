# WeTV provider

CINVO registers WeTV as an isolated provider identity. The adapter in `site/wetv-provider.mjs` validates official WeTV URLs, normalizes title and episode metadata supplied by an approved integration, and creates an official-site playback target.

## Playback boundary

The adapter intentionally returns `mode: official_external` and `mediaUri: null`. A WeTV browser login or VIP badge does not authorize CINVO to reuse browser cookies, extract protected media URLs, or move a protected session into Media3.

Native Media3 playback remains disabled until Tencent/WeTV provides an approved playback SDK/API or a written integration method that explicitly permits third-party playback. Until then, the supported fallback is opening the official WeTV page or app.

## Catalog boundary

No undocumented WeTV API, private endpoint, account token, or page-session data is assumed. Catalog ingestion must use an approved public feed or documented partner interface. The adapter accepts validated metadata from that future integration; it does not fabricate catalog entries.

## Tests

Run:

```sh
node --test site/tests/provider-model.test.mjs site/tests/wetv-provider.test.mjs
```
