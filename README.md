# MobileCare Pro Ultimate 0.18.1 — desktop workshop privacy (experimental)
Desktop-only patch, based on 0.18.0. Order CSV exports now respect the current search and status filter. The existing CSV columns stay in place, but customer name, phone and notes are empty by default. The owner may opt in for a single export and confirm the number of matching records. The option resets after an attempted export, filter changes and logout; CSV files are not encrypted, and other free-text fields may contain private information. No new permissions, network transmission, storage format, account, session or Android signing changes. Android 0.18.0 and versionCode 18 remain unchanged.

# MobileCare Pro Ultimate 0.17 — attended file sharing
This experimental Internet-only release provides consensual screen viewing plus explicit single-file offers up to 512 KiB in either direction. The recipient chooses whether and where to save. Screen clicks on the desktop identify a reference point and can be sent as an optional text guide; they never inject system touch. All sharing is transient, end-to-end encrypted, and requires a verified session. Older versions continue screen viewing but cannot use file offers.

# MobileCare Pro Ultimate 0.15 — Internet only
Open the desktop companion, create a seven-digit internet invitation, and enter it in Android. Compare the separate verification label using a trusted channel. Both people approve; Android then requests screen sharing and shows the sharing notification. Only screen viewing is supported remotely. The desktop dashboard listens only on loopback. No LAN discovery, direct IP, mobile file access, keyboard/touch, or reverse computer control is available. Local diagnostics and workshop tools remain available. Render Free may take time to wake up and has usage limits.

APK updates require the same package name and signing certificate, and a higher version code. Install the Google Play update if the original was installed from Play; standalone APKs cannot replace a differently signed copy. Do not delete the original before preserving its data.

# MobileCare Pro 0.10 — attended internet screen-sharing beta
MobileCare Pro by Sharmani Tech. Historical notes below describe earlier releases.
The experimental internet screen view uses a seven-digit, one-use invitation,
explicit independent approval on Windows and Android, an independently compared
64-bit verification label derived from ephemeral P-256 ECDH and HKDF-SHA256,
and AES-256-GCM encrypted JPEGs. Android requires screen capture consent and a
foreground sharing notification. Either party can stop, and the relay expires
idle sessions. The internet mode is view-only: no keyboard, touch, files,
USB, shell or remote PC actions are routed through it. Free hosting may sleep
or throttle. No guarantee of continuous connectivity.

## 0.11 Ultimate — workshop tools
The local desktop dashboard now has persistent repair orders, technician labels,
inventory, customer-selected CSV/JSON export, simple printable service receipts,
warranty dates and cash/cost summaries. It is a single-operator local store,
not a cloud CRM or compliant e-invoicing system. Windows checks are read-only
and built-in tools open visibly; USB detection and ADB/Fastboot require official
drivers/tools. Firmware hashing has a 128 MiB browser limit, does not establish
compatibility and does not flash devices. The Android diagnostics lab has
screen and touch tests, reported battery/temperature/storage/RAM, available
sensor values, sound, vibration and camera app launch. The rule-based troubleshooting
guide does not call an AI service. Internet screen viewing remains separate and
view-only. No iOS client or unattended access is included.

### 0.12 experimental follow-up
- Local optional workshop owner/technician accounts (after setup, workshop API requires a session; technicians are read-only, only assigned orders, without financial fields or phone numbers). The same Windows user still has filesystem access. No cloud customer database.
- Optional local Ollama integration, explicitly selected installed model (manual input only), no automatic execution, no cloud API key or paid service. The rules assistant still works without Ollama.
- Read-only problem-device/driver and iPhone USB detection, Windows optional driver update UI.
- Android internet relay HTTPS health check, initiated by the device owner.
- Native iOS diagnostic SwiftUI source only; no full-device iOS control, no signed IPA.
- Historical 0.12 functionality; LAN controls are no longer available in 0.15.

### 0.13 desktop workshop update (Android APK remains 0.12)
- Pre-/post-repair checklists, due dates and overdue status/filters, printable results.
- A stale edit revision prevents overwriting an order changed in another tab.
- Password-protected local workshop backups: AES-256-GCM and PBKDF2-SHA256, randomized salt and nonce, authenticated versioned format. Preview counts before replacement, and keep a pre-restore encrypted recovery copy. Only the local owner can export or restore. No staff account secrets are included. No automatic cloud upload.
- A backup is not a substitute for Windows filesystem permissions, and a forgotten backup password cannot be recovered. Back up the previous database before any downgrade: earlier desktop versions do not retain new fields when saving orders.


### 0.17 — Foreground shared workshop
A phone owner may explicitly enable a foreground-only MobileCare workspace. The technician can update a small note, three checklist items, and select one of three workspace panels. Updates use a separate authenticated encryption key and short-lived consent lease. Leaving the workspace immediately prevents further application of updates locally, clears the shared document, and requests revocation. No OS input injection, accessibility service, background control, other-app navigation, or arbitrary commands are supported. The workspace is not a general phone remote-control feature.
