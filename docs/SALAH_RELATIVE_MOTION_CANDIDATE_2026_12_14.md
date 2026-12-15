# Relative-motion Salah candidate — 14 December 2026

## What changed

The experimental automatic path now uses one platform-independent
`RelativeSalahMotionDetector` in `core:prayer-engine`, with small Android/shared
sensor-window adapters. It compares gravity directions and ordered holds rather
than hard-coded signed X/Z ranges. It learns a reference automatically; pocket,
participant and requested rak'ah count are not detector inputs.

It requires bow → upright return → first prostration → intervening sit → second
prostration before the first prayer confirmation/count. Later seated-state names
come from sequence history. A model prediction alone cannot confirm the
experimental path. The existing normal model-only path is preserved.

The estimator tolerates low-spin pocket wobble without averaging a bow and its
upright return into the same hold. It rejects invalid input, duplicate/out-of-order
timestamps and stream gaps. An abandoned unconfirmed bow expires after two
minutes; it is not joined to unrelated later movements. A phone that was held
before being pocketed can acquire a new stable reference automatically. An active
session cannot reclassify putting the phone down as a new upright reference.

An unconfirmed candidate no longer sets the Android service's `isPrayerActive`
flag or suppresses ordinary activity tracking. Existing DND/announcement choices
are neither enabled nor disabled by installation.

This remains an experimental motion estimator, not proof that Salah was completed.
Fixed phone rotations are covered by geometry tests, but that is not validation
of every pocket position, loose placement, person or everyday activity.

## Model/feature safety

No bundled TFLite/ONNX model or normalization asset is changed. v4 remains a failed
model candidate, used diagnostically while the experimental motion path counts.
No unreviewed live or draft label is promoted into supervised training data.

The new **contract-3 candidate** feature API encodes mean pitch/roll sine/cosine
at indices 16–19 and minimal circular spreads at 24–25. Its Python and Kotlin
implementations avoid the artificial 360° jump at ±180°. All existing contract-2
feature APIs and deployed model inputs remain unchanged. Contract 3 must be
explicitly paired with a newly trained matching model/normalization artifact;
its presence is not a claim that such a model was trained or installed.

## Verification and limits

Tests cover complete versus incomplete cycles, actual-count independence,
arbitrary fixed 3-D phone rotations, short wobbly returns, clock/sensor gaps,
stale candidates, initial phone handling, phone-down termination, walking,
standing, chair sitting, bending, and misleading model predictions. Buffered
sensor tests cover continuous and batched callbacks.

Local regression inputs are the existing, already-inspected 2/3/4-rak'ah files.
Negative controls are the three existing NOT_PRAYING recordings in `train_ready`.
Sensor labels and requested counts are removed from recognition inputs. Counts
are compared only afterwards. Original hashes must stay unchanged.

Private reports live under
`work/salah_recording_audit/signal_analysis_20261214/`; they must not be treated as
new training records. Passing these regressions and synthetic rotations is **not
independent accuracy evidence**, and it does not verify a new live prayer. The
previous missed three-rak'ah prayer remains a real failure of the earlier build;
its exact cause is not retrospectively proven by this candidate's replay results.

The shared source uses the same core; Apple monitoring remains opt-in, app-open
only. An Android installation does not constitute iPhone/iPad device validation.

## Verified build and Samsung installation

Installed with `adb -s R5GYC5FPXWT install -r` on 14 December at approximately
20:06 local time. Built and installed APK SHA-256 both equal
`46c319e16a1f25394ee65da902217ff8d3787d3634193597c2ee6bde9089b28f`.

Final targeted checks passed: 42 prayer-engine JVM tests, 42 prayer-engine iOS
simulator tests, 188 shared JVM tests, 33 Android detection/status tests and 12
Python feature/training-contract tests. Two optional private-input tests were
skipped in the standard suites. Shared iOS-simulator source compilation passed.

Final private replays produced one session each with counts `[2]`, `[3]`, `[4]`.
Three recorded NOT_PRAYING controls (22,962, 1,901 and 905 windows) produced no
confirmed sessions through the relative-motion path. These are development
regressions, not a general accuracy score.

The broader first test selection also found a separate Home screenshot-baseline
mismatch (`ExpandedSalahLayoutTest`); no Home artwork/layout or screenshot baseline
was changed to hide it. The final detection-focused selection passes.

Eight protected preference-file hashes and both original on-device recording
hashes are unchanged after installation. Detection, DND and announcements were
already enabled; their choices were preserved, not enabled by the agent. System
DND remained off. The app starts and the new `relative_stage` diagnostic is present
in the device log. Accelerometer/gyro registration is 20,000 µs with no batching;
observed lag was 57–58 ms, paired skew 0 ms, queues 0/0 and stale samples 0. The
sensor wake lock was held. This verifies installation and fresh input only—**no
new live prayer has been verified**.

Installation evidence:
`work/salah_recording_audit/install_relative_candidate_20261214-200533/`.

## Prayer-detected notification follow-up

At the user's request, the Android tracker posts a silent **Prayer detected**
notification on the transition to a confirmed detector session. In the current
experimental path this follows the first complete ordered cycle—not merely
starting the sensor service or seeing an initial candidate posture. Its body
explicitly says **Experimental motion estimate** and reports observed cycles.

The notification has an app icon and tap-to-open action, is dismissible, expires
after ten minutes, and uses a separate `salah_detection_status` channel. Repeated
posture/count callbacks do not repost it; a one-minute cooldown also suppresses
state flapping. It is independent of the existing voice-announcement preference.
No voice, vibration, DND bypass, full-screen activity, or new permission grant is
added. Android app/channel notification blocks are respected. An existing channel
is never recreated to undo a user's choice.

Tests exercise the actual motion-sequence confirmation boundary, notification
contents, silence, deduplication, later sessions, permission/channel denial,
disabled experimental detection and pre-Android-13 behavior. A simulated test
notification must never be presented as proof of a detected live prayer.

## 15 December: reproduced partial four-rak'ah capture

The complete new recording is `salah_live_20261214_202406_8622aa4d.jsonl`, SHA-256
`c78a4f61d8bd150071f4d5e0fa2113399b4a361b144401328f0c89c254a24ce6`.
It contains 3,429 windows over 370.886 seconds. Timestamps increase; median spacing
is 108 ms and the largest gap is 173 ms. All labels remain unreviewed. The installed
APK was verified as the notification build with hash
`32786e854e5e656e1f3738927e5f10411a094ab99d3e94ad8ac61ed606840d98`.

Sensor-only replay through the as-installed compiled detector reproduces sessions
`[2, 1]`, not one four-cycle session. At about 230–233 seconds the third upright
return is stable, but about 7.6° from the saved upright frame. The saved bow is
about 9.6° from that frame, making the prior return limit about 5.8°. The return
is rejected; ten seconds without accepted evidence ends the two-cycle session at
238.698 seconds. Later movement is restarted as a new one-cycle session. The
matching background log closes at approximately 20:28:04. This is a reproduced
recognition failure, not evidence of a large sensor-delivery gap.

The correction recognizes a separate stable return only when it progresses back
toward upright, departs clearly from the held bow, and stays in a bounded upright
cone below the minimum prostration angle. The observed return frame is carried
forward. The replay also exposes an early, slightly unsettled reference obscuring
the fourth bow. A new upright reference is refined once from its longer stable
hold and then frozen, rather than continuously absorbing a slow bow. Counts are
neither summed across sessions nor forced to the requested count.

A second wall-clock timeout in the Android service used a throttled log timestamp
and the diagnostic model's count. That could preempt the sensor-time completion
result and log zero instead of the observed motion count. Completion now has one
owner, `AutomaticSalahRecognition`, with its existing sensor-time inactivity/gap
safeguards retained.

Private evidence and replay reports:
`work/salah_recording_audit/four_rakah_partial_20261215-100528/`.

The final correction replays this complete recording as **one session `[4]`**,
with observed cycle increments at 89.363, 173.341, 246.992 and 298.249 seconds.
The earlier 2/3/4 captures still replay as `[2]`, `[3]`, `[4]`; the same three
recorded negative controls still have no confirmed sessions. The new regression
tests also cover slow bows, so reference refinement cannot simply learn a slow
bow away. No recorded label or requested count is an input to these replays.

Final targeted checks pass: 46 prayer-engine JVM tests, 46 prayer-engine iOS
simulator tests, 188 shared JVM tests and 42 Android detection/notification/status
tests; two optional private-input tests are skipped. Shared iOS simulator source
compilation and the demoDebug APK build pass.

Installed and launched on Samsung `R5GYC5FPXWT` at approximately 10:38 on
15 December. Built/installed APK SHA-256 matches:
`b01ce888d6c8a155715c94a68d59d04b338c6905896aef9f85b84965b5400f3d`.
Eight protected preference files and all three original on-device recordings
have unchanged hashes, including the complete new capture. System DND remains
off; existing experimental choices and model/normalization assets are preserved.
Fresh relative input is observed with 60–64 ms lag, 3 ms pairing skew, queues 0/0
and no stale samples. Notification behavior is retained and its targeted tests
pass. This verifies the reproduced correction, installation and input health;
**a new live prayer on this corrected build is not yet verified**.

Install evidence: `four_rakah_partial_20261215-100528/install_103809/` beneath the
private audit directory.
