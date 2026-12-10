# Salah Model v3 — explicit diagnostic deployment

The user explicitly opted to install an unreliable experimental model for testing.
This is **not** a claim that the >90% target was met.

## Model identity

- Deployment/model version: **3**.
- Sensor-feature compatibility contract: **2**, unchanged `[1, 20, 30]` input.
- Outputs: **9 classes**, including `RISING_TO_QIYAM` and `NOT_PRAYING`.
- Source experiment: `public_clean_wisdm_20261209_seed42`.
- Recorded local held-out classification accuracy: `0.4196816208393632`.
- TFLite SHA-256:
  `a5c1b1d9015f5c6cc0c5d9dfbe4d9b2d5c67c405a095080703cbe77b8a4d5e55`.

`training/salah_model/model_versions.json` records the previous bundled v2 and
this v3 deployment, including the experiment, feature contract, status and hashes.
An explicit future model deployment must use an increasing version (automatic
unless `--model-version` is supplied). Reinstalling the same APK keeps its version.
Exporting a new deployment does not silently reuse an existing tracked number.

## Build isolation and safety

`--deploy --force-deploy` now writes **only** `app/src/demoDebug/assets/`, marked
`experimental=true`. Those generated diagnostic files are Git-ignored. The
regular model in `app/src/main/assets/` is unchanged, so release/prod variants
do not silently acquire the experimental weights. Normal `--deploy` still
requires the production quality gates to pass.

The app verifies the model bytes against the hash in its normalisation metadata,
checks tensors/labels and the feature contract, and refuses experimental markers
in non-debug builds. Model version and feature version are deliberately separate:
deploying v3 must not pretend that the 30 sensor features changed.

Experimental posture/count observations are labelled accordingly. DND and prayer
announcements are **disabled by default**, not treated as approved model effects.
The user subsequently explicitly opted in to testing detection, DND, and alerts.
Debug-only **Experimental test controls** now expose these separate local opt-ins
and a **Stop all prayer testing** action. DND additionally requires Android's
special access permission; the app cannot grant that to itself.

Spoken test alerts say “Experimental prayer detection,” or the user can select
vibration. These prayer-only test choices do not unmute other activity alerts.
Disabling detection suspends both effects; disabling DND restores DND changes
owned by this detector. No automatic prayer-completion record is added. The
model remains experimental and its version stays **v3** when test switches change.
All provisional live labels still require review before training use.

The opted-in device configuration was applied and verified through the
demoDebug-only `SalahTestOptionsReceiver`, protected by Android's `DUMP`
permission (shell/system diagnostics, not ordinary external apps). It reported
model v3, detection running, DND requested with policy access granted, and
spoken test announcements enabled. This changes runtime test preferences, not
weights, validation status, or the tracked model version.

The user can change or stop those options in **Settings → Salah Training →
Start Data Collection → Testing → Test controls**. **Stop all prayer testing**
persists the off state and restores DND changes owned by this detector. The debug
receiver has no registration in prod/release variants, and it cannot enable a
non-experimental model through this test command.

The training page separates **Record**, **Library**, and **Testing**. Full-prayer
recording is the primary action; pocket/participant details and posture training
expand on demand. Library holds recordings, collection progress, 3D review, and
sensor diagnostics. Testing keeps runtime opt-ins separate from expandable model
metadata. The portrait scroll viewport reserves space above floating navigation;
landscape uses the space already reserved by the app's side navigation. These
layout changes preserve saved test options and do not change model v3.

## Export command used

```bash
TF_NUM_INTRAOP_THREADS=2 TF_NUM_INTEROP_THREADS=2 \
.venv-salah-public/bin/python training/salah_model/export_tflite.py \
  --model_dir training/salah_model/output/public_clean_wisdm_20261209_seed42 \
  --deploy --force-deploy --model-version 3
```

This exact version is already registered; a subsequent export must get a new
deployment number. Build/installing the already-exported v3 assets does not need
another export. To return to the regular model, remove only the generated
demoDebug overrides and rebuild; never overwrite the regular assets with failed
candidate weights.

The conversion passed executable TFLite verification and ten synthetic
Keras/TFLite parity probes (maximum absolute output difference approximately
`1.19e-7`). This verifies conversion consistency, **not** real prayer accuracy,
both-pocket generalisation, or reliable rak'ah counting.
