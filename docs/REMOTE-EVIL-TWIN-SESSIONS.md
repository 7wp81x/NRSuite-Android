# Remote Evil Twin Sessions

Date: 2026-12-10
Scope: Remote Evil Twin only

## Purpose

Remote Evil Twin captures credential candidates from the portal submission
pipeline. When no matching WPA2 M1/M2 handshake is available at the time of
capture, those candidates cannot be verified immediately.

This feature keeps those candidates in a dedicated remote-session history and
lets the operator attach a handshake later. Attaching a handshake re-verifies
every captured candidate and promotes only a confirmed password into the normal
Credential Manager.

USB Evil Twin does not use this workflow. It captures EAPOL locally and can
verify candidates directly during the active session.

## UI placement

Remote Evil Twin tabs:

```text
[ Overview ] [ Sessions (N) ] [ Logs ] [ Visitors ] [ HTML Templates ]
```

Remote Captive Portal does not show the Sessions tab.

The Overview tab shows a compact callout when sessions are waiting for a
handshake. The button opens the Sessions tab.

## Session card behavior

Session actions use a compact layout:

```text
[ Attach handshake ]  [ Candidates ]  [ ⋮ ]
```

The attach-handshake menu offers saved handshakes, custom PCAP, and `.22000`
import. Delete is in the overflow menu and requires confirmation.

When a session becomes `Verified`, the card shows only a prominent verified
password with a copy action by default. The full candidate list remains
available through the Candidates expansion.

## Session states

```text
Active
Needs handshake
Verifying
Verified
No match
```

Individual candidate states:

```text
Pending
Cracked
No match
Invalid length
```

## Lifecycle

1. Remote Evil Twin starts.
2. A remote session record is created with a device ID, SSID, BSSID, channel,
   timestamps, and an initially empty candidate list.
3. Every captured credential is appended to both the live session and the
   remote-session store.
4. If a matching handshake is captured during the run, candidates are verified
   immediately.
5. When the remote session stops:
   - if a candidate matched, the session becomes `Verified`;
   - if a handshake was attached but no candidate matched, it becomes `No match`;
   - otherwise it becomes `Needs handshake`.
6. Pending remote sessions are not written to the normal Credential Manager
   store.
7. A verified password is promoted to Credential Manager as a normal
   Evil Twin credential session.

## Attaching a handshake later

From the Sessions tab, the operator can attach:

- a saved/scanned handshake capture;
- a custom PCAP;
- an imported Hashcat `.22000` WPA*02 record.

The app:

1. Parses the selected capture.
2. Requires a complete M1/M2 handshake with a matching BSSID.
3. Uses the session SSID, falling back to the handshake's detected SSID.
4. Verifies every captured candidate.
5. Updates per-candidate states.
6. Marks the session `Verified` or `No match`.
7. Promotes only the first confirmed password to Credential Manager.

## Persistence

App-private store:

```text
filesDir/RemoteEvilTwinSessions/remote_evil_twin_sessions.json
```

This is separate from:

```text
filesDir/Credentials/sessions.json
```

Raw pending candidates therefore remain separate from validated credential
history. Session records include attached-handshake metadata and verification
attempt counts for later reference.

## Current limitations

- Remote Evil Twin only; USB Evil Twin intentionally excluded.
- PMKID-only verification is not supported.
- A handshake must have a complete WPA2 M1/M2 pair.
- The first matched candidate is promoted; additional matching candidates
  remain visible in the remote-session history.
- Session files are app-private but not yet encrypted with Android Keystore.
