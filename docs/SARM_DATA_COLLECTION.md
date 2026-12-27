# SARM event data collection

The `demoDebug` Salah Training Lab has a separate **SARM research capture** card for the
paper's three event labels:

- `ST`: standing
- `STB`: standing to bowing
- `STP`: standing to prostration

**Everyday activity** (`BACKGROUND`) is an additional negative control for
the four-class preview. Keep these clips out of the three-class research manifest.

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

## Quality and review

During recording, the progress bar tracks the first 120 paired windows and
displays the largest timestamp gap. The saved clip must have 120 windows
spanning 11–13 seconds, strictly increasing timestamps with gaps no larger
than 400 ms, five finite readings on every accelerometer and gyroscope axis,
and consistent session and event labels. Retake clips that fail these checks.

Open **Review clips** to inspect pitch over time and pocket placement. Approve
a usable take for independent review or exclude it. Undo returns it to pending.
The progress chips count local approvals toward a starter goal of ten per
activity. This goal does not establish that the dataset is adequate for training.
Decisions are stored in a sibling `.jsonl.review` file with the session ID and
status. The raw recording stays unchanged. Neither local approvals nor
exclusions are automatically included in an offline training run.

## Offline preview

The debug card summarizes the 120-window confusion matrix from
`app/src/demoDebug/assets/sarm_preview_report.json`. It uses the saved
leave-one-session-out evaluation, with provisional labels. It does not
measure the installed detector or update when clips are added.

To regenerate the report with NumPy and scikit-learn installed, use new output paths:

```sh
.venv-salah-public/bin/python training/salah_model/sarm_preview.py \
  --report /tmp/new-sarm-report.json --model /tmp/new-sarm-preview.json
```

Review the results and copy only the report to the debug asset path before
rebuilding. The four-class forest is incompatible with the three-class
shadow loader.
