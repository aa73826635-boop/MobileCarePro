# MobileCare Pro — Privacy policy (internet screen-sharing beta)
Developer: Sharmani Tech. Support: aa73826635@gmail.com, +966547435058.
The phone owner voluntarily initiates each support session. In LAN mode, chosen
screen content, diagnostics, and optionally a user-selected folder or touch
actions are exchanged only with the authorized computer. In internet screen
mode, MobileCare uses Render to match a one-use seven-digit invitation and
relay encrypted screen images. The relay handles ephemeral public keys, random
session tokens, IP-based request limits, expiration and encrypted images held
temporarily in volatile memory, with no permanent screen-image storage.
Render acts as hosting provider and may process network/operational metadata.
The computer and phone must independently compare verification labels and
approve each session. Android requests screen capture consent and shows the
foreground sharing notification. The session stops on expiry, screen lock,
loss of connection, or user stop. Internet mode does not provide file access,
remote commands, keyboard, or touch. There are no advertising or analytics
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
