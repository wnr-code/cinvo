# Donor PiP — draft, not production-ready

- Private donor linking is explicit opt-in and separate from public leaderboard consent. A linked attempt and its ownership are inserted in one D1 batch; it cannot be claimed retroactively by attempt ID. Previously anonymous donations without an account link cannot automatically be attributed.
- Entitlement requires a signed, matched donation callback recorded in `donation_events` and the same payment ID on the paid donation. Polling alone is insufficient. The session endpoint returns only an eligibility boolean and fails closed.
- Do not enable `CINVO_DONOR_PIP_ENABLED` or `CINVO_DONOR_PIP_SCHEMA`, apply schema, deploy, or sell on the basis of this draft until D1 batch atomicity, real payment callbacks, retry/race conditions, session changes, consent and production migration are verified end-to-end. Existing leaderboard schema is also required by the entitlement query.
- Native ExoPlayer PiP has a manual button and an onUserLeaveHint attempt; support varies with device, OS, permissions and playback source. WebView/WeTV PiP is not implemented. Confirm OS-version gesture behavior and playback/lifecycle on actual devices before release.
- A verified Zevo callback includes `paid_at` in the inspected source, but Zevo may substitute creation/receipt time when provider time is absent. The production deployment and end-of-month ranking semantics remain unverified.
- Rotation and keep-screen-on changes are compiled, not proof of on-device playback behavior. Verify while playing, paused, leaving the activity, returning, changing episodes and after rotation.

- A real anonymous Rp2,000 production donation was verified end-to-end on 2027-01-01 (Zevo PAID, delivered callback, CINVO PAID and one matching event). This validates the existing donation path only; the donor-link and ranking schemas/features were not enabled and PiP entitlement was not exercised.
