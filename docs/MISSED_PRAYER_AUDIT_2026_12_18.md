# Missed prayer investigation — 18 December 2026

## Scope and preserved evidence

The user reported a missed prayer and confirmed the before-noon window of
approximately 11:08–11:13 AM. Investigation took priority over installation.
The user also confirmed the phone stayed in their pocket throughout. Do not
explain the miss by assuming it was set down; treat it as a carried-phone
recognition failure requiring further investigation.
The user reported two actual rak'ahs. This is investigation ground truth only,
not an input to recognition, a training label, or permission to alter the
pending suggestion or existing prayer marks. The recorded estimate of one is
therefore an undercount, not proof of a correct one-rak'ah detection.
No prayer was repeated for testing and no expected rak'ah count, pocket choice,
participant or training label was supplied to inference. No recordings, labels,
suggestions, marks, DND/voice/audio settings or models were changed.

Evidence is saved locally under
`work/salah_recording_audit/missed-prayer-20261218-135508/`:

- Original 69,013,252-byte detection log spanning the morning, plus the three
  newer detection logs.
- Original log SHA-256:
  `ffcdbd216abbd9e2e4cfece733e7319f0b98b8a09399efe64d47ed65164b5887`.
- `before-noon-excerpt.log`, `session-transition-summary.txt`, live logcat,
  preferences/prayer-log snapshot, raw-recording archive and installed APK hash.
- The original raw-recording directory contains four recordings, all dated
  December 14 or 16. There is no December 18 raw 50Hz recording to replay.

The currently installed APK at capture was
`fe6c44f33cb59228939e4e621f4dff1a0cdbf2bce6e6d60d35b6fe53cecc3364`.
It was installed after the reported morning prayer. The 11:08 session appears
in the preceding long-running log, not a log created by that midday update.

## Observations, not yet a proven root cause

- Sensors and the model were active; the before-noon failure is not explained
  by the later vehicle suppression around 13:07. Vehicle protections remain
  unchanged.
- A motion-derived candidate starts around 11:08:23. An ordered floor sequence
  eventually raises its observed count to one at approximately 11:10:02.
- From about 11:10 through 11:13, the relative detector stays in NEXT_CYCLE and
  publishes the retained SUJUD interpretation. The sparse INPUT diagnostics
  show nearly stable gravity in that stretch, rather than a recognized rise
  into another cycle. This alone does not establish the user's physical pose
  or prove that the phone was set down.
- The session completes at 11:13:17 with an observed count of one. A matching
  experimental motion-pattern suggestion exists in PENDING state. It is not
  a confirmed prayer mark and has not been auto-reviewed.

The per-window log contains summarized pitch/roll/magnitudes and only sparse
gravity/RMS diagnostics. It is not an exact replacement for the original five
accelerometer and gyroscope samples in each 100ms window. Any reconstructed
trace must be labelled approximate; do not present it as an exact raw replay.

Next: isolate the standing/floor-frame ambiguity in that confirmed carried-
phone window, and add a justified
regression only if evidence supports a code change. Do not weaken the ordered
bow/return/two-prostration requirement or vehicle safeguards to force a count.
The pending widget/icon APK does not contain a prayer-detection fix.
