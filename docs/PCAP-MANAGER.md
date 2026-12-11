# PCAP Manager

Date: 2026-12-11
Scope: Android capture inventory and cleanup

## Purpose

PCAP Manager centralizes saved capture files from app storage and the selected
NRSuite SAF root. It provides a read-only inventory first, then controlled
sharing, opening, and deletion.

## Scan sources

- app-local `Pcap/`
- app-local `AutoHandshake/captures/`
- selected root capture trees:
  - `Pcap/`
  - `Handshake/`
  - `Handshakes/`
  - `Captures/`
  - `NRuGochi/`

## Entry metadata

Each entry shows:

- filename
- size and modified time
- SHA-256 content hash
- complete handshake count
- detected SSIDs/BSSIDs
- app-local or external SAF source
- duplicate status

## Status badges

- `Cracked`
- `Used`
- `Protected`
- `Duplicate`
- `External`
- `Unreadable`

## Deduplication

Files are grouped by SHA-256 content hash. The newest file is treated as the
retained copy; older identical files are marked `Duplicate`.

## Reference protection

PCAPs are protected when referenced by:

- credential sessions,
- saved WPA Cracker sessions,
- Remote Evil Twin session captures,
- attached Remote Evil Twin handshake references.

Protected files cannot be deleted until the referencing session is removed.
Auto-handshake index references are displayed as `Used` but are not treated as
permanent protection.

## Actions

- Open in WPA Cracker
- Share
- Delete with confirmation
- Multi-select cleanup with confirmation
- Refresh

Deleting an external SAF entry removes the actual selected file. This is called
out explicitly in the confirmation dialog. There is no automatic deletion.
