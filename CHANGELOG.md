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
