# WPS Pixie Auto Queue Reliability and RSSI Policy

Date: 2026-12-11
Scope: Android WPS Pixie Dust

## Auto queue progression

Auto Pixie processes one target at a time, strongest RSSI first.

Terminal behavior:

- PSK recovered: the current target is marked `PSK_RECOVERED`; remaining
  targets are marked `SKIPPED` because Auto Pixie intentionally stops after the
  first successful PSK recovery.
- PIN recovered but PSK incomplete: queue processing continues while the
  current WPS session completes M4–M8.
- Failure: the current target is marked `FAILED` and the next queued target
  starts after a short delay.

### Stuck-queue protections

- A terminal `wps_pixie_progress` event without a usable result schedules a
  fallback failure after two seconds.
- A `wps_pixie_psk` event with a blank password or missing target advances the
  queue as a failure instead of leaving the target permanently `RUNNING`.
- A 120-second per-target watchdog fails the current target and advances the
  queue if no terminal result is observed.
- User stop still cancels the queue intentionally.

## RSSI policy

`-75 dBm` is a recommended minimum, not a hard cap.

### Manual target

Selecting a weaker target and pressing Start opens a confirmation:

```text
Weak WPS signal
Target RSSI is -82 dBm. The recommended minimum is -75 dBm.
[ Cancel ] [ Try anyway ]
```

### Auto Pixie

The Auto Pixie confirmation shows:

```text
Recommended: N
Below -75 dBm: M
```

If weak targets exist, the user can choose:

- `Recommended only`
- `Try all`
- `Cancel`

`Try all` retains weak targets as queued with a warning in each target card.

WPS Pixie only supports WPA/WPA2-PSK and WPS-enabled targets. It is authorized
testing only and should be used only on networks you own or are explicitly
permitted to test.
