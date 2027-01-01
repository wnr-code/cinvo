# CINVO payment credential deployment notes

Production, 2027-01-01: the Zevo whSecret replacement was tested and activated. The CINVO receiver accepts `CGS_WH_SECRET`, `CGS_WH_SECRET_NEXT` and (if configured) `CGS_WH_SECRET_PREVIOUS`. Both currently configured webhook secrets should remain available for in-flight deliveries until a separate, validated cleanup plan is approved.

The replacement Zevo application API key was verified without creating a payment, then production CINVO was updated to use `CGS_APP_API_KEY_NEXT` preferentially. A real Rp2,000 payment was confirmed PAID at Zevo and CINVO with one matched donation event. Zevo API-key rotation was then confirmed and the previous API key revoked.

**Do not remove or overwrite `CGS_APP_API_KEY_NEXT`**, or deploy old code that only reads `CGS_APP_API_KEY`: the old key has been revoked and donation creation/status would fail. The fallback to `CGS_APP_API_KEY` in code provides compatibility for other environments where only that key is configured; it is not a production rollback path now that the old key is revoked. Any future variable rename requires a separate staged migration and validation. Do not put credentials in Android, source control, logs, or chat.

The real payment was anonymous and did not exercise private account linkage, donor entitlement, public ranking, PiP, Coin, or their schema. Their rollout remains gated on the separate checks in `DONOR-PIP-VALIDATION.md`. In particular, a successful `paid_at` callback does not prove the timestamp was provided by the payment provider rather than Zevo's fallback; do not activate monthly ranking until reliable paid-time provenance is addressed.
