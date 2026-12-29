# MobileCare Pro — desktop 0.18.1 (2026-12-29)

- Repair order CSV uses the same search and status filter as the visible table, including the overdue filter.
- Keep existing CSV header and column order; blank customer name, phone and notes by default. Owner may include them with one-time opt-in and explicit count confirmation. Reset opt-in after export attempts, filter changes and logout; disable export when no orders match.
- Add regression tests for filter, overdue/delivered/cancelled handling, private fields, consent, empty selection, owner role and CSV escaping.
- Desktop display version 0.18.1. Android unchanged (0.18.0, versionCode 18); no signing key, storage schema, relay, permission or remote-control changes. Experimental Windows build without embedded APK.

# MobileCare Pro — 0.18.0 (2026-12-27)

Experimental update from 0.17.0 (not a merge into the legacy 0.6.0 branch).

- Revoke local screen, pairing and session-scoped file/workshop state before contacting the relay during shutdown.
- Prevent late relay replies from restoring an ended session; deny frame access when not paired.
- Hide the last screenshot and session tools immediately after local Stop or local status/frame timeout. Do not restore a requested-to-stop session before confirmed termination.
- Release the Android workshop session reference as soon as projection stops and erase local shared notes/checks when its lease ends; preserve Android's consent prompts.
- Cancel outstanding session-scoped relay requests when termination or relay error is detected. Add UI regression tests for stale replies and lost status.
- No new permissions, remote input mechanisms, data collection or background session modes.
- Version code 18; minSdk 24, targetSdk 36 unchanged. Android build artifacts are unsigned; Windows experimental artifact does not embed an APK. Same 0.17 attended relay protocol.

Validation: CI builds and regression tests required before testing on hardware. No production or Play release authorized by this change.
