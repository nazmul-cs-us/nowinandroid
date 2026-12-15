# Driving false-positive investigation — 15 December 2026

## Observed evidence, not an accuracy claim

The installed APK was `9ab5ad52575cd2bd8cd55f5018e37905ab87bb2704e35264a9a16357638c7260`.
Device reads were restricted to Samsung `R5GYC5FPXWT`; no sound or settings change
was triggered during log collection. Evidence is in
`work/salah_recording_audit/driving_false_positive_20261215-150349/`.

The stored logs show raw Google IN_VEHICLE entry at 12:03:01.418, prayer detection
notifications at 12:05:40.024 and 12:23:02.112, and vehicle exit at 12:29:58.937.
Reliable speed was also recorded (39.1 km/h at 12:04:09; 15.2 km/h at 12:19:04).
The user reports using the phone in the vehicle, not praying.

The per-window sensor/detection log exposes a second concrete bug:

| Time | Detector output | Pitch | Roll | Count |
|---|---|---:|---:|---:|
| 12:05:39.417 | JALSA | 44.4° | 7.3° | 0 |
| 12:05:39.557 | SUJUD | 44.4° | 7.3° | 1 |
| 12:23:01.254 | JALSA | 45.6° | 10.5° | 0 |
| 12:23:01.384 | SUJUD | 49.1° | 6.2° | 1 |

Thus essentially one held tilt was counted as successive, different postures in
130–140 ms. The estimator's broad prostration/seated angle ranges overlapped, and
the already-mature hold could advance both states. A synthetic held-phone negative
reproduces one false cycle in the old implementation (expected 0, observed 1).

These are **logged derived sensor measurements**, not a complete raw-array replay.
The logs contain pitch/roll, magnitude of mean acceleration/gyro and periodic axis
means/gyro RMS. No new December-15 five-sample/six-axis JSONL recording was found in
the normal recording folder. Full arrays and per-window gyro RMS cannot be
reconstructed exactly from these summaries. Saved detector labels are not human
posture ground truth.

## Corrections

- Floor-pose transitions require physically distinct gravity directions: the
  intervening sit must be separated from the first prostration, and the second
  prostration must depart from the learned seated pose. The same held candidate
  can no longer become all three merely by traversing overlapping angle regions.
- Raw IN_VEHICLE transitions are preserved separately from the generic activity
  label and Travel Dua's mutable eligibility state. Generic STILL in traffic does
  not clear this prayer-safety context.
- Fresh, credible high-speed location evidence also suppresses prayer counting.
  Poor/missing/stale speed is not treated as proof of a vehicle exit. Context uses
  elapsed time and a boot ID; out-of-order/future/stale transitions are ignored.
- Known vehicle context blocks the background inference path and the live recorder's
  counting path. Raw recording can continue, explicitly labelled as vehicle-suppressed,
  with no automatic human-review or training promotion.
- Vehicle interruption aborts an estimate as IDLE, **not COMPLETED**. It must not
  create a completed-prayer review suggestion. Notification and speech paths check
  vehicle context independently, including delayed TTS initialization. Prayer-owned
  DND is not enabled while suppressed; an already-active prayer-owned DND session is
  restored without changing the user's saved choices.

## Conservative policy and limits

IN_VEHICLE authority is held until explicit exit, bounded to six hours to avoid an
indefinitely stale latch. Recent credible speed has a 90-second hold, and explicit
exit has a 30-second settling period. This may delay automatic recognition shortly
after parking; manual prayer tracking remains available. No new location/activity
permission is requested and no Travel Dua, volume, DND or announcement preference
is enabled/disabled.

This addresses known vehicle evidence and the reproduced same-hold counting bug.
It is **not** proof that sensor-only recognition can reject all phone handling when
vehicle context is unavailable. Logged-event replay, synthetic negatives and old
prayer regressions must not be presented as a new real-world driving validation.
Existing pending suggestions and user-confirmed/manual prayer marks are not deleted
or relabelled automatically. Model weights and original recordings remain unchanged.

The separately approved per-prayer volume-slider correction was paused for this
safety issue and is not implemented by this change.
