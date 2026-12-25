# SARM event data collection

The `demoDebug` Salah Training Lab has a separate **SARM research capture** card for the
paper's three event labels:

- `ST`: standing
- `STB`: standing to bowing
- `STP`: standing to prostration

Choose one event per take. After a short countdown, the app records a 12.5-second
raw motion clip (50 Hz sensors grouped into 100 ms windows). The extra half-second
helps ensure there is at least one complete 12-second SARM feature window despite
sensor startup jitter. Set pocket placement and an anonymous participant code in
**Recording details** when available; never use a person's name.

Files are written separately from posture-training data to:

```text
Android/data/<app-package>/files/sarm_event_data/
```

Each JSONL row includes the selected event code and
`sarm_annotation_status=pending_independent_review`. It intentionally has no
posture label and is not loaded by the posture trainer or live detector. Captures
are participant-selected, not independently verified. Do not mark an event as
verified just because it was selected in the capture UI.

The offline SARM evaluator still requires an independently reviewed manifest
(`ST`, `STB`, `STP`, source file, session and time interval, with
`human_verified=true`). Only reviewed intervals should be included. The paper's
SARM model has no non-prayer category and does not count rakʿahs, so its results
must remain separate from full prayer-detection claims.
