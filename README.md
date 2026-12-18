# MobileCare Pro Android · 0.3.0

Consent-based local-network Android screen sharing, diagnostics and optional remote touch. The device owner chooses a trusted computer, approves screen sharing, and explicitly opts into remote touch for each session. Android Accessibility is only used to dispatch tap, hold, swipe, back and home gestures; the service does not retrieve accessibility window content, record typed text, or execute arbitrary commands. An ongoing notification offers a stop action; the app revokes control when the session ends, the phone locks or capture geometry changes, and automatically disables the touch service after a control session.

The debug APK is intended for initial testing on the device owner's own phone; it is not a production-signed release. GitHub Actions builds and verifies the APK. The Windows viewer is delivered separately with the exact APK embedded.
