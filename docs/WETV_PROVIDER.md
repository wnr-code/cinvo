# WeTV provider

WeTV is integrated through the same CINVO provider flow as the other sources:

1. The Worker reads the public WeTV catalogue page and returns validated series metadata.
2. CINVO opens the series detail endpoint and displays the episode list.
3. Selecting an episode opens that official WeTV episode page in an in-app WebView.

## Official playback and account boundary

The WebView uses its own persistent Android WebView cookie store. A user signs in to WeTV inside CINVO; the official website handles account state, VIP entitlement, player authorization, and playback. CINVO does not export cookies, copy tokens, extract media URLs, or send protected streams to Media3.

Media3 playback of WeTV VIP streams is not implemented. It requires an approved Tencent/WeTV SDK or documented partner API that explicitly permits third-party playback.

## Catalogue and detail boundary

The Worker parses only public HTML metadata from `https://wetv.vip`. It accepts series and episode page links on the exact official host, applies response-size and redirect limits, and never returns media playlists, keys, or stream URLs. Unknown page layouts return an unavailable response rather than fabricated entries.

## Routes

- `GET /api/v1/providers/wetv/catalog?lang=id|en`
- `GET /api/v1/providers/wetv/detail?path=/id/fullplay/...`

## Tests

Run:

```sh
node --test site/tests/wetv-provider.test.mjs site/tests/wetv-catalog.test.mjs
```
