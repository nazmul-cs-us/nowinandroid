# Synthetic pocket-motion research data

`training/salah_model/simulate_raw_motion.py` generates procedural accelerometer
and gyroscope streams. It does not recover missing measurements from diagnostic
logs and does not train, export, deploy, or renumber any model.

## Samsung inspection, December 11, 2026

The connected Samsung `R5GYC5FPXWT` had Salah diagnostic summaries but no app raw
training directory and no matching JSONL export under Downloads. Two diagnostic
logs were copied read-only to a new audit directory under `work/salah_simulation/`.
These summaries contain model predictions and scalar motion summaries, not the
six original sample arrays. No predictions were promoted to ground truth.

The user then explicitly requested generated simulation data instead of making a
new physical recording, specifying **four rak'ahs and a front trouser pocket**.

## Generation

```bash
.venv-salah-public/bin/python training/salah_model/simulate_raw_motion.py \
  --output work/salah_simulation/NEW_UNIQUE_OUTPUT \
  --sessions 12 --rakahs 4 --seed 42 \
  --reference-manifest work/salah_simulation/SAMSUNG_AUDIT/manifest.json
```

The reference manifest is optional and is used only for provenance. Its absence
does not change the generated trajectories. Existing output directories are
refused, not replaced.

- `raw_samples/`: 50 Hz simulated six-axis samples and procedural phase IDs.
- `windows/`: five samples per sensor per 100ms, with recalculated summaries.
- `features/`: causal `[20, 30]` sequences from the existing feature extractor,
  plus synthetic target-phase labels. Sequences do not cross session boundaries.
- `scenarios/`: phase durations, target poses, speed, seed, and noise settings.
- `manifest.json`: file hashes, counts, restrictions, and optional audit reference.

The initial generated dataset is
`work/salah_simulation/synthetic_4rakah_front_trouser_20261211_v1/`.
It contains 12 sessions, 141,165 raw samples, 28,233 windows and 28,005 sequences.

## Scope and restrictions

The simulator uses smooth phone orientation and position trajectories. Gravity
and translation acceleration are transformed into phone coordinates; angular
velocity comes from the same rotation trajectory. Conservative bias, noise, sway,
tempo and pause variations are added. Each scripted rak'ah has two distinct
prostrations separated by sitting, and the final cycle has a seated finish.

**This is not a validated biomechanical or clothing/pocket model.** The target
phone angles are explicit assumptions. Procedural phase labels include the smooth
approach to each target pose; they are not independent human annotations or proof
of real-world prayer recognition.

Every model window is marked `collection_mode=synthetic`, `synthetic=true`,
`human_reviewed=false`, `dataset_split=train`, `evaluation_allowed=false`, and
`deployment_allowed=false`. All variants share one synthetic source group and
cannot count as different real people or independent validation/test sessions.

The normal JSONL training loader deliberately rejects these synthetic rows.
The NPZ tensors are available for explicit controlled training experiments, not
automatic admission to the ordinary training pool. Any later integration must
preserve provenance, prevent split leakage and evaluate gains on independently
reviewed real held-out prayers and ordinary activities. No accuracy claim follows
from performing well on scripted motion.

The installed experimental v3 model, its feature-contract version, detection
settings, original Samsung logs and existing local training recordings were not
changed. Generated datasets stay under Git-ignored `work/`.

## Humanoid replay in demoDebug

The Training Lab's **Library → Simulated motion → Choose simulation** entry
opens one generated session in the existing humanoid viewer. Reach the lab via
**Settings → Salah Training → Open Training Lab**. Existing play, pause, seek,
speed, camera and body-shape controls are reused. The loaded sensor windows also
work with the existing scatter/gravity views and explicit model analysis.

The figure is driven by the file's **procedural posture labels**, not reconstructed
full-body joints from a pocket sensor and not successful model recognition. Its
header/deck say synthetic/scripted. Model-vs-script agreement is not real accuracy.

This entry is debug-only. Files are read from the app-private
`files/salah_simulations/` directory, separate from real recording storage and its
training/review counts. The importer rejects real-recording modes, missing
synthetic restrictions, malformed sensor arrays, mixed identities and discontinuous
timestamps. Files are not relabelled, renamed, or written back by replay. The 12
generated window files were copied there under their original synthetic filenames
and verified against their local SHA-256 hashes. Models and recording settings
were not modified by that transfer.

## Verification

```bash
.venv-salah-public/bin/python -m unittest discover \
  -s training/salah_model -p test_simulated_motion.py -v
```

Tests cover phase structure, gravity at rest, gyroscope/rotation consistency,
determinism, finite sensor/features, current feature compatibility, refusal to
overwrite existing outputs and exclusion by the normal training loader. The
initial dataset's 48 generated file hashes and all NPZ tensor shapes were also
checked. This validates generation and packaging, not real prayer accuracy.
