# Salah shadow-model comparison

The `demoDebug` prayer detector and live-prayer recorder can run two December 22
candidates alongside the currently bundled detector:

- `false_positive_candidate_20261222`
- `no_augmentation_candidate_20261222`

Both candidates are diagnostic only. Their predictions appear in the live
recording screen and as throttled `SHADOW_ONLY` entries under the
`ActivityDetection` log tag, but are not passed to prayer recognition, posture
confirmation, or rakʿah counting. The production detector and `main` assets are
unchanged. Shadow inference is restricted to the `demoDebug` variant.

These candidates have not passed the current quality gate (45.83% and 41.86%
held-out accuracy respectively); each has 0 F1 on Sujud and Jalsa. Shadow output
must not be interpreted as reliable prayer detection.

Generate the local, ignored TFLite assets with:

```bash
.venv-salah-public/bin/python training/salah_model/export_shadow_candidates.py
```

The exporter validates each tensor/normalization contract, writes distinct
`salah_shadow_*.tflite` and metadata assets under `app/src/demoDebug/assets/`, and
does not overwrite the active `salah_detector.tflite`. Assets are intentionally
git-ignored; without generating them, the app skips shadow comparison and keeps
using its existing detector.
