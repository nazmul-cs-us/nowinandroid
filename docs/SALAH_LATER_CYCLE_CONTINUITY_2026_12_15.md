# Salah later-cycle continuity — 15 December 2026

## Observed failure

The reported four-rak’ah prayer has four repeated motion motifs around
16:28:44–16:34:21 local time. The installed experimental motion estimator counted
the first at 16:29:53.524, missed the second bow, and completed a one-cycle session
at 16:30:41.249. Later bow candidates lost the return transition and reset.
Periodic sensor-health logs continued through the interval with unchanged
dropped/stale counters. This is a recognition-state failure, not evidence that
the sensors or app stopped.

Today's evidence contains rounded directions and magnitude of mean gyro, not
the original five-sample raw windows or true gyro RMS. An exact replay of this
particular prayer is therefore unavailable. The analysis and representative
regressions must not be presented as raw replay or new hardware validation.

## Correction

The shared `RelativeSalahMotionDetector` now distinguishes **initial
confirmation** from **continuation of an already confirmed ordered cycle**:

- Initial confirmation retains its existing 5° bow gate and directional floor
  check. There is no shortcut from an expected count or model prediction.
- Only after a full ordered cycle, a later stable bow may be as shallow as 1.5°.
  Crossing that boundary starts a separate candidate hold, rather than averaging
  the shallow bow into a long standing plateau.
- A later return may settle sideways inside a bounded 12° standing cone. It must
  depart from the bow by a distinct amount, scaled up for larger bows so normal
  bow wobble is not called a return.
- Continuation floor holds must match the learned prostration family within 25°
  and be closer to that family than to the current standing reference. This
  prevents an intermediate standing/bow wobble from becoming the first floor
  hold and swallowing the actual next bow/return.
- Rising into the next standing frame permits bounded lateral drift up to 15°,
  while remaining at least 8° from **both** preceding prostrations and 25° from
  the seated family. Neither floor hold can become its own next standing pose.
- Both prostrations and the intervening sit remain separately required. One
  held tilt cannot count several stages. A sensor gap/reset clears all learned
  continuation frames and restores the stricter initial-confirmation gate.

The ten-second no-evidence timeout is **not lengthened**. The correction retains
valid transitions instead of concealing the failure with a longer timeout.
Vehicle authority still aborts counting and prayer effects independently.
Model assets, target/pocket selections, prayer marks, labels, DND/voice choices
and adhan preferences are not changed by the detector correction.

## Regression evidence

Before the correction, representative shallow-bow and lateral-reference tests
failed, and the Android session test ended before its second floor sequence.

The final candidate passes:

- Representative shallow continuation, laterally displaced standing/returns,
  one four-cycle synthetic session under fixed phone rotations, and long final
  sitting without extra counts.
- Negative continuation cases: no return, no new bow/return, held-bow wobble,
  and loss of the learned continuation privilege after a sensor gap.
- Original **raw-window** replays of the two-, three-, older four- and latest
  four-rak’ah captures as `[2]`, `[3]`, `[4]`, `[4]`, without source labels,
  expected targets or model predictions entering recognition.
- All three original NOT_PRAYING captures with no confirmed sessions.
- Android session arbitration and portable/shared session parity regressions.

The first implementation attempt was rejected because it regressed the older
three-rak’ah and latest four-rak’ah captures. Scaling the bow-departure check and
requiring the floor prototype to be nearer than standing corrected those
regressions; failed evidence is retained rather than hidden.

Local evidence:
`work/salah_recording_audit/four_rakah_one_detected_20261215-164704/`.

Sensor-only recognition remains experimental. Passing stored recordings and
synthetic regressions does not establish general accuracy or verify another live
prayer on the Samsung or iPhone/iPad.

## Built verification

- Prayer-engine JVM: 59 passing tests, including eight new continuation tests.
- Prayer-engine iOS simulator: the same 59 tests passing.
- Shared JVM: 189 passing checks, one optional private-recording check skipped.
- Targeted Android: 87 passing checks, one optional check skipped.
- Shared iOS simulator source compilation and demo debug APK assembly succeeded.
- Final full-fidelity raw replays again returned `[2]`, `[3]`, `[4]`, `[4]` and
  no confirmed sessions for all three NOT_PRAYING controls.
- Built APK SHA-256:
  `002e5ffa92b2a3f8b8bd3a00dd9b74f1156feb57782d79257e98d08fffe09c67`.
- Experimental model/normalization asset hashes and original evidence hashes
  remain unchanged. No new model was trained or deployed.

The first read-only installation preflight found the Samsung disconnected. After
the user reconnected it and explicitly requested installation, the tested APK
was installed on **Samsung R5GYC5FPXWT only** at approximately 17:26 local time.
The installed APK hash matches the build above.

Immediately after installation all 30 preference-file hashes, three original
recordings and 19 protected static-file hashes matched the fresh pre-install
snapshot. Android alarm stream indices and DND were unchanged. The app was then
opened; startup and fresh per-window sensor callbacks were observed without a
fatal startup exception. The subsequent prayer-settings difference was only an
automatic GPS latitude/longitude/altitude refresh; notification/volume choices,
prayer marks, recording context, artwork, voice and detection preferences were
unchanged. The phone disconnected after this startup check.

The installed update also includes the separately tested vehicle suppression
and prayer-specific volume editor. Installation/startup do **not** establish
live prayer accuracy, and no prayer repetition or audio preview was requested.
Installation evidence is in the audit's `install_20261215-172607/` directory.
