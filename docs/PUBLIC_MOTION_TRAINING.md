# Public motion data for automatic pocket-prayer recognition

## Goal and limits

The product goal is to recognise an actual prayer and count completed rak'ahs
while a phone remains in a pocket. Public activity data helps reject ordinary
movement; it does **not** supply Ruku, Sujud, two-prostration cycles, prayer
completion, or ground-truth rak'ah counts.

Standing in daily life can be physically identical to Qiyam at the phone.
Likewise, a generic seated position cannot identify Tashahhud. Those distinctions
need temporal prayer evidence, not relabelled public standing/sitting examples.
Local, reviewed complete prayers remain necessary for evaluation, including
2-, 3-, and 4-rak'ah prayers and normal non-prayer movement.

## Sources inspected

### WISDM 507 — enabled, phone streams only

- Source: <https://doi.org/10.24432/C5HK59>
- Attribution: Weiss, G. (2019). *WISDM Smartphone and Smartwatch Activity and
  Biometrics Dataset*. UCI Machine Learning Repository.
- UCI lists **CC BY 4.0**. No conflicting restriction was found in the bundled
  README or dataset-description PDF. Retain the attribution and source notice.
- 51 participants; 18 daily activities. The dataset-description PDF confirms
  the **phone was in the pocket**; watch streams are not used.
- Accelerometer units are **m/s²**, gyroscope units **rad/s**. Nominal frequency
  is 20 Hz, but actual phone streams can have different sensor rates. Alignment
  therefore uses the raw nanosecond timestamps, not row numbers.
- Only the overlapping interval of matching participant/activity streams is
  used. Linear resampling creates a 50 Hz input grid, never extrapolates, and
  splits at source gaps over 200 ms. Upsampling does not add measured information.
- Ordinary sitting/standing and hand-only activities are exported for
  false-positive evaluation. Pose fine-tuning uses only walking, jogging, stairs,
  and kicking, avoiding contradictory context-free static-pose labels.

Pinned UCI outer ZIP SHA-256:
`6e0147f181d8f5275918db65eeb9dc842a0185d37cb6b2f30cbf74ee6e205469`

Bundled description PDF SHA-256:
`1d378fb33f871714cf2b1fbec65bab7eeed93e1892fc1460d80e45c022ce92ba`

### UCI HAPT 341 — quarantined, not enabled for model training

- Source: <https://doi.org/10.24432/C54G7M>
- 30 participants, waist-mounted phone, real 50 Hz acceleration and gyroscope.
- Unlike original UCI HAR's overlapping 128-sample windows, HAPT includes raw
  continuous signals and explicit activity boundaries. These are suitable for
  constructing genuine non-overlapping model windows without stitching duplicates.
- **License conflict:** UCI's listing says CC BY 4.0, but the downloaded README
  explicitly says “Any commercial use is prohibited.” No deployment permission
  is inferred from this contradiction.
- `import_public_motion.py` requires `--research-only`, marks every exported
  row and manifest non-deployable, and retains the original README. The public
  training loader does not accept this dataset. Resolve permissions before any
  product use; no HAPT data was added to the enabled training export.

Pinned ZIP SHA-256:
`4ac4ae064227c07045a99551876b54d204837e995e298b6488559e209b3deb09`

## Setup

Use a fresh Python **3.11** environment. Do not copy a virtual environment across
machines or alter macOS security settings to load invalid native packages.

```bash
python3.11 -m venv .venv-salah-public
.venv-salah-public/bin/python -m pip install -r training/salah_model/requirements-public.txt
```

The requirements pin Keras 3.3.3 with TensorFlow 2.16.2 / NumPy 1.26.4. An
unconstrained newer Keras can fail with `NoneType copy mode not allowed` in this
TensorFlow/NumPy combination.

## Download and import

From the repository root:

```bash
mkdir -p work/public_motion
curl --fail --location \
  'https://archive.ics.uci.edu/static/public/507/wisdm+smartphone+and+smartwatch+activity+and+biometrics+dataset.zip' \
  --output work/public_motion/wisdm-507.zip

.venv-salah-public/bin/python training/salah_model/import_wisdm_motion.py \
  --archive work/public_motion/wisdm-507.zip \
  --output training/salah_model/data/public/wisdm_507_budget50_20261209 \
  --max-windows-per-activity 50
```

Choose a **new** output directory for each import; existing data is never
overwritten. Archives are read by explicit member name, never `extractall`.
Archive and exported-file SHA-256 checks fail closed.

The verified initial import produced **45,350 100-ms windows** from all 51
participants. All labels remain `NOT_PRAYING`, with original activity,
participant, recording, sensor placement, sampling and license metadata retained.
The importer writes `public_dataset_manifest.json` and source notices alongside
the JSONL files. Large downloads/imports are ignored by Git, not committed or
copied into app assets.

Participant partitions are deterministic: **35 train, 8 validation, 8 test**.
The dynamic-only pose-training subset contains 6,950 / 1,550 / 1,550 windows.
All recordings and activities from one public participant stay in one partition.

## Training integration

```bash
MPLBACKEND=Agg TF_NUM_INTRAOP_THREADS=2 TF_NUM_INTEROP_THREADS=2 \
.venv-salah-public/bin/python training/salah_model/train_salah_detector.py \
  --data_dir work/salah_training/clean_20261209 \
  --public_data_dir training/salah_model/data/public/wisdm_507_budget50_20261209 \
  --output_dir training/salah_model/output/public_candidate_20261209_seed42 \
  --epochs 60 --batch_size 32 --lr 0.0005 --stride 3 \
  --augment --augment_factor 4 --seed 42
```

Public samples are an explicit opt-in. The original local-data loader continues
to reject `collection_mode=public_dataset`; do not rename or masquerade them as
manual/guided phone recordings. The public loader verifies the source, units,
negative labels, file digests, participant identities and partition assignments.

Local sessions are split **before** public data is appended. Public subjects are
not passed into the exhaustive local session splitter and cannot be reshuffled
across its partitions. Class balancing/augmentation applies only to training;
normalisation is fitted only on training data. Local negative recordings are
still required to evaluate the actual app's sensor domain.

Use `prepare_dataset.py --output-dir NEW_DIRECTORY` to build a separate curated
copy first. Preparation and loading now reject reviewed recordings that claim a
target prayer count but contain no Sujud labels; raw files are not relabelled or
deleted. See `SALAH_ACCURACY_PLAN.md` for the findings and measured comparisons.

The report includes public attribution, archive digest, subject-split policy,
resampling limitations, configuration and trainer hash. It also separately
reports accuracy/F1/counts on the **untouched local held-out test set**. A model
cannot clear deployment gates just by classifying easy public negatives well.

This is participant-isolated for public negatives, **not** proof of unseen-person
prayer recognition: local prayer recordings still need participant metadata and
broader independent coverage.

New local research recordings can now include an anonymous participant code and
`front_trouser` / `shirt_chest` pocket placement. The context is frozen at capture
start and preserved through label review. When local participants are known,
sequence grouping and split-readiness checks use people rather than recording
IDs, keeping the same person's different pockets out of opposing partitions.
Unknown legacy data is not silently backfilled or mixed with identified people.

## Validation and deployment

```bash
.venv-salah-public/bin/python -m unittest discover \
  -s training/salah_model -p 'test_*.py' -v
```

`deployment_quality.py` rejects public sources with conflicting licenses or
unverified provenance and requires the local test set to meet the same accuracy,
per-class F1 and sample-count gates as the combined result. Training writes a
candidate into a new output directory; it never deploys automatically.

The default sequence policy is now `causal` (current-posture targets using only
past context), and checkpoint selection is `val_local_macro_f1`. Use
`--sequence_policy uniform` to reproduce the old input-construction policy; the
historical experiment table also predates the macro-F1 checkpoint change.

For new participant/pocket studies, build a separate context-complete cohort:

```bash
.venv-salah-public/bin/python training/salah_model/prepare_dataset.py \
  --require-recording-context --output-dir work/salah_training/NEW_CONTEXT_COHORT
```

Unknown legacy files remain intact and are not assigned guessed identities.
Keep the same anonymous code for the same real person across pockets/days; don't
create new codes to make repeated recordings look like independent people.

The classification accuracy gate now requires **strictly greater than 90%** on
both the combined test set and, when public data is used, the separate local test
set. This is a release requirement, not a claim that the current model meets it.
The code does not yet have a validated end-to-end session/rak'ah evaluation runner;
passing these posture-level gates alone must not be presented as >90% prayer or
rak'ah-count accuracy.

Before shipping, also evaluate **false confirmed prayer sessions per hour** and
**exact rak'ah counts** on complete, independently reviewed prayers. Posture
classification accuracy alone is not that end-to-end result. The app's current
automatic monitor/session-boundary behavior must also be validated with the
screen off and the phone in the pocket.
