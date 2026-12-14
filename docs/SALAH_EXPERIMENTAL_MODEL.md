# Salah Model v4 — explicit diagnostic deployment

The user explicitly opted to install an unreliable experimental model for testing.
This is **not** a claim that the >90% target was met.

## Model identity

- Deployment/model version: **4** (staged for the Samsung demoDebug build).
- Sensor-feature compatibility contract: **2**, unchanged `[1, 20, 30]` input.
- Outputs: **9 classes**, including `RISING_TO_QIYAM` and `NOT_PRAYING`.
- Source experiment: `work/salah_training/20261214_synthetic_candidate01/candidate`.
- Real held-out development accuracy: **24.31%**; validation macro-F1 **0.1675**.
- Real-only controlled baseline: **32.56%**; this candidate is not an improvement.
- Training supplement: 1,383 explicitly synthetic, training-only sequences at loss
  weight 0.2, alongside 5,535 balanced/augmented real sequences. Real validation,
  test partitions and normalization statistics are unchanged.
- Quality gates: **failed**. The user explicitly requested replacement after
  seeing the results. No independent end-to-end prayer/rak'ah benchmark validates it.
- TFLite SHA-256:
  `b56ca9aa3705e9b5ec508f29f69061891946aa81d6808bb4c2d204a57d381e45`.
- Normalization metadata SHA-256:
  `1694f55a05164f8174b674ef9c64e67682ecef097b00f4182d6ee14ba8ee8311`.

`training/salah_model/model_versions.json` records the previous bundled v2 and
v3 and v4 deployments, including the experiment, feature contract, status and hashes.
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
deploying v4 must not pretend that the 30 sensor features changed.

Experimental posture/count observations are labelled accordingly. DND and prayer
announcements are **disabled by default**, not treated as approved model effects.
The user previously opted in to testing detection, DND, and alerts with v3.
Replacing weights does not enable any new runtime opt-ins.
Debug-only **Experimental test controls** now expose these separate local opt-ins
and a **Stop all prayer testing** action. DND additionally requires Android's
special access permission; the app cannot grant that to itself.

Spoken test alerts say “Experimental prayer detection,” or the user can select
vibration. These prayer-only test choices do not unmute other activity alerts.
Disabling detection suspends both effects; disabling DND restores DND changes
owned by this detector. No automatic prayer-completion record is added. The
model remains experimental and its version stays **v4** when test switches change.
All provisional live labels still require review before training use.

Historically, the v3 opted-in device configuration was verified through the
demoDebug-only `SalahTestOptionsReceiver`, protected by Android's `DUMP`
permission (shell/system diagnostics, not ordinary external apps). It reported
model v3, detection running, DND requested with policy access granted, and
spoken test announcements enabled. This changes runtime test preferences, not
weights, validation status, or the tracked model version.

The user can change or stop those options in **Settings → Salah Training →
Testing → Test controls**. **Stop all prayer testing**
persists the off state and restores DND changes owned by this detector. The debug
receiver has no registration in prod/release variants, and it cannot enable a
non-experimental model through this test command.

The training page separates **Record**, **Library**, and **Testing**. Full-prayer
recording is the primary action; pocket/participant details and posture training
expand on demand. Library holds recordings, collection progress, 3D review, and
sensor diagnostics. Testing keeps runtime opt-ins separate from expandable model
metadata. The portrait scroll viewport reserves space above floating navigation;
landscape uses the space already reserved by the app's side navigation. These
layout changes preserve saved test options. The latest page adds a larger filled
recording action, tonal research-data metrics, review routing and direct Settings
navigation; there is no intermediate “Open Training Lab” button.

## Exact replacement and backup

The existing candidate TFLite was staged without re-exporting or changing its
source artifacts:

```python
deploy_android_artifacts(candidate / "salah_detector.tflite", candidate, root,
                         experimental=True, model_version=4)
```

This exact version is already registered; a subsequent export must get a new
deployment number. Building/installing already-staged v4 assets does not need
another export. Original v3 assets and the prior registry were copied, without
modification, to:

`work/salah_training/20261214_synthetic_candidate01/deployment_backups/v3_20261214_105709_287496/`

The regular v2 model remains in `app/src/main/assets/`, SHA-256
`e0d11fd835cc549694b9570e7c30d35acf80a0cd889089cb1a4d3f830ede4772`.
Never overwrite those normal assets with failed candidate weights. Installation
is restricted to Samsung **R5GYC5FPXWT** using `adb install -r` to preserve app
data. If it is disconnected, leave installation pending; do not use another phone.

The candidate conversion passed executable TFLite verification with input
`[1,20,30]` and output `[1,9]`. This verifies execution compatibility, **not** real
prayer accuracy, both-pocket generalisation, or reliable rak'ah counting.
