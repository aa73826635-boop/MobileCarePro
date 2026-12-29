# MobileCare Pro — Privacy policy (internet screen-sharing beta)
Developer: Sharmani Tech. Support: aa73826635@gmail.com, +966547435058.
The phone owner voluntarily initiates each support session. Since version 0.15, the mobile support connection is internet only. MobileCare uses Render to match a one-use seven-digit invitation and
relay encrypted screen images. The relay handles ephemeral public keys, random
session tokens, IP-based request limits, expiration and encrypted images held
temporarily in volatile memory, with no permanent screen-image storage.
Render acts as hosting provider and may process network/operational metadata.
The computer and phone must independently compare verification labels and
approve each session. Android requests screen capture consent and shows the
foreground sharing notification. The session stops on expiry, screen lock,
loss of connection, or user stop. Internet mode does not provide file access,
remote commands, keyboard, or touch. Version 0.15 removes the LAN mode, accessibility service, and custom keyboard from the installed application. There are no advertising or analytics
SDKs. Do not share sensitive screens. Contact support for privacy questions.

## Ultimate local workshop features
Repair-order customer names, optional phone numbers, device descriptions,
warranty dates and financial entries are manually entered and stored in a
local JSON file under the operator's user configuration directory. Inventory
and technician labels are also stored there. They are not transmitted through
the relay. The operator can deliberately export records locally, and must
protect access to the computer and exported files. The local Android diagnostic
report reads device model/build, battery/storage/memory/display information,
network type and available sensor values. It does not collect IMEI, phone
number, camera photos, or location, and the user explicitly chooses whether
to share the report. The app opens the system camera only when requested.

## Version 0.12 additions
Optional local workshop accounts store usernames, salted password-derived hashes
and roles in the operator's configuration directory. Passwords are not stored
in plaintext; local account control does not encrypt records or prevent a
Windows account with file access from reading them. Session tokens are held in
memory. The technician view is limited to assigned orders (without phone or
amounts). Workshop records are not uploaded to Render.
The optional AI helper sends only the question manually entered by the operator
and the selected model to an Ollama instance listening on 127.0.0.1. It does not
automatically send customer records, diagnostic reports, screen content or
files. Review the local model service configuration; do not enter personal
information or credentials. Model responses are advisory and never executed.
The Android connection test performs a user-initiated HTTPS request to the
existing relay health endpoint, without a pairing code or device report.
Network metadata may be processed by the host. The iOS source prototype gathers
only local device and connectivity information and lets its owner share the report.

## Desktop 0.13 workshop update
The owner may record expected delivery dates and manually assessed before/after
repair-check results. Data remains on the local computer. Password-protected
workshop backups use authenticated encryption and are created only by explicit
owner request. They contain customer/workshop records, not staff passwords or
account files. Restoring requires local preview and confirmation, and preserves
a new encrypted recovery copy of the prior database locally. This does not
encrypt the active local workshop database or change Windows account permissions.

## Version 0.17 — attended single-file exchange and touch guidance
When both participants use 0.17 and approve a verified session, either participant
may explicitly select and offer a single file of at most 512 KiB. File name and
content are encrypted using direction-specific session keys before transmission.
The relay holds at most one opaque offer per participant in volatile memory for
up to 90 seconds; offers are discarded upon acceptance, rejection or session
termination. No remote folder enumeration, arbitrary commands, background file
collection, or automatic installation is provided. The recipient explicitly
checks incoming offers and chooses where to save or declines. A technician can
also manually offer a short text instruction indicating a reference point on
the displayed screen; the phone user decides whether to perform that action.
No accessibility service or remote system touch is enabled.


### 0.17 — Foreground shared workshop
A phone owner may explicitly enable a foreground-only MobileCare workspace. The technician can update a small note, three checklist items, and select one of three workspace panels. Updates use a separate authenticated encryption key and short-lived consent lease. Leaving the workspace immediately prevents further application of updates locally, clears the shared document, and requests revocation. No OS input injection, accessibility service, background control, other-app navigation, or arbitrary commands are supported. The workspace is not a general phone remote-control feature.


## Desktop 0.18.1: order CSV exports
The local owner can deliberately export only the orders matching the current search and status filters. Customer names, contact numbers and notes are empty by default. An explicit one-time opt-in and confirmation are required to include them. CSV is not encrypted, and device descriptions and other free-text fields may still contain personal information. Review the file before sharing it. No new data collection, transmission or database fields are introduced.
