# iPhone/iPad parity port — 14 December 2026

## Scope

- Portable automatic Salah motion recognition and timestamp-paired sensor windows.
- Direct Settings → Salah Training navigation, Record/Library/Testing views,
  full-prayer capture, and explicit unreviewed/legacy recording states.
- Retained reading content/page position and off-main text/tajweed loading.
- Prayer-aware morning/evening/bedtime Interests sources, exact Fortress
  invocation navigation, and deferred refresh while reading.
- Recording-specific QDC timing inventory, filtering, verified matching downloads,
  and playback-bound ayah highlighting.

The approved navigation, Qibla layout, existing reciter IDs, media, bookmarks,
artwork, fonts and preferences are not migrated or replaced by this change.
No DND, Focus, announcement, notification or playback setting is enabled.

## Important limitations

### Salah on Apple platforms

Live monitoring is **opt-in and app-open only**, default off. iOS may suspend
CoreMotion in the background or when locked. The app pauses monitoring on
inactivity; it does not misuse background audio/location or promise Android's
foreground-service behavior. Training temporarily pauses the app-wide monitor
without changing the saved preference.

New captures convert CoreMotion acceleration from g into Android-compatible
specific-force m/s² (`-g * 9.80665`); gyro stays rad/s. Hardware uptime timestamps
anchor wall-clock export times. A serial operation queue pairs bounded sample
queues, rejects stale data, and assembles five-sample windows. Physical Apple
sensor orientation, cadence, and prayer detection still need verification.

The motion fallback requires a plausible pocket-aligned upright hold and ordered
postures. It learns axis signs without participant, placement, or target inputs.
Other placements and everyday-activity false positives need independent testing.
There is **no established general accuracy percentage or 100% accuracy claim**.

Apple retains the existing normal seven-class ONNX model/normalization pair.
Android's experimental v4 is neither converted nor copied into the Apple app.

### Recover prayers after locking

This separate experimental switch in Prayer Settings is off by default. On a
supported iPhone it requests up to 12 hours of accelerometer data via
[CMSensorRecorder](https://developer.apple.com/documentation/coremotion/cmsensorrecorder/recordaccelerometer(forduration:)).
Returning to the app renews the request. The operating system can continue a
previously requested recording through suspension or termination. The app cannot
renew an expired request while terminated or guarantee coverage after a force quit.

On return, the app checks background intervals against the saved local schedule.
It searches from 5 minutes before to 2 hours after each prayer regardless of
notification preferences. These are search limits only. Delayed prayers or prayers
spanning a boundary can be missed. Without schedule coverage it checks the entire
recorded background interval. Allow 3 minutes for recent samples to become available.
Turning the switch off cancels analysis and discards pending intervals. Core Motion
can finish its recording and retain samples for up to 3 days.

The replay detector checks ordered holds, matching prostrations and final sitting.
It offers 2–4 observed cycles for manual review. It saves no raw samples and never
marks a prayer automatically. The sample replays are development regressions on
existing recordings. Independent accuracy on iPhone is unknown.

#### Device verification

1. Regenerate the project with `cd iosApp && xcodegen generate`. Build on a
   physical iPhone. With recovery off, confirm no recovery authorization prompt.
2. Enable recovery, deny Motion & Fitness access and verify the explanation.
   Then grant access, enable recovery and check the requested end time.
3. With the phone in a trouser pocket, lock before starting. Compare known
   2, 3 and 4 rak’ah sessions with the estimates in Settings and Today's Salah.
   Repeat with ordinary walking, sitting and bending to check false positives.
4. Reopen immediately, then after three minutes. Check cold launch and repeated
   foreground transitions, a session across midnight, and overlapping prayer
   windows. Verify no duplicate review, and no completion until confirmation.
5. Disable during pending analysis and check that it cannot add a review.
   Verify that the existing live monitor and Training Lab still work independently.

### Recording safety

Existing recordings are read without conversion or relabeling. Legacy camelCase
files remain readable, with unspecified units explicitly flagged. Unverified
units cannot be used in model-quality analysis.

New exports use schema 2 snake_case JSONL, explicit units, sensor provenance and
hardware timestamps. Live labels are unclassified/model/motion estimates, never
automatically human-reviewed. The selected 2/3/4-rak'ah length is research metadata
only. No recordings are admitted to training and no model training is performed.
The review screen compares labels with model output; it is not a full supervised
label-editing/approval workflow and agreement is not independent accuracy.

### Interests and reading

Routine sources are deterministically retrieved from Fortress chapters 27 and 28,
filtered for matching wording, and opened at their exact invocation position.
The knowledge model can enrich headings; it does not choose the routine source.
Prayer-based discovery windows are not religious rulings about valid adhkar times.

The reading tile retains its prepared text, tajweed and page while its preview
leaves composition. iOS uses stored mushaf page numbers, not Android's dynamic
pagination engine. Device swipe/frame-time benchmarks remain outstanding.

### Audio and timings

`qdc-<id>` identifies a recording, not merely a person. The timing filter reads
the matching-pair inventory and never changes the selected reciter or starts
playback. Inventory availability is not a claim that local audio was verified.

Before timed playback, iOS verifies provider/audio SHA-256, byte size, recording
and Surah identity, complete verse coverage, and measured audio duration. Local
audio paths include recording/hash versions. The playback owner snapshots that
exact pair; unsupported/translation/audio-only tracks cannot inherit its timings.
There is no stretching, proportional timing, or silent alternate recording.

The current Alafasy recording 7 inventory withholds Surahs 14, 60 and 82. Recording
10 has no published pairs. Unsupported QDC pairs fail explicitly; audio-only
catalog recordings remain separately selectable.

## Verification

Commands used for compilation and shared checks:

```sh
./gradlew :shared:compileKotlinIosSimulatorArm64
./gradlew :shared:compileKotlinIosArm64
./gradlew :shared:testDebugUnitTest :shared:iosSimulatorArm64Test
```

Private replay is opt-in and never bundles recordings in either app:

```sh
SALAH_REPLAY_FILE=/absolute/path/to/consented-recording.jsonl \
SALAH_SHARED_REPLAY_REPORT=/absolute/path/to/new-report.json \
./gradlew :shared:testDebugUnitTest --tests '*SharedSalahPrivateReplayTest*' \
  --no-configuration-cache --rerun
```

Replay supplies sensor windows only, not draft or reviewed labels as predictions.
Session counts are regression evidence on inspected Android recordings, not Apple
hardware validation or independent accuracy evidence. Xcode integration and UI
checks must be reported separately from Kotlin compilation/shared unit tests.
No physical iPhone/iPad has been installed or modified during this port.
