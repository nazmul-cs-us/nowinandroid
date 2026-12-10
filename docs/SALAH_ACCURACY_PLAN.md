# Automatic pocket-prayer detection: >90% acceptance target

## Agreed product behavior

- The phone remains in either a **front trouser pocket** or a **shirt/chest pocket**.
- The user prays normally. No posture selection or pocket selection is required
  during ordinary use.
- Recognise a real prayer, count complete rak'ahs, and end the session without
  treating routine standing, sitting, bending or walking as prayer.

Placement labels are needed in the **research recordings and evaluation** so we
can measure each condition. They are not intended as a new runtime prompt.

The research recorder now has **Recording context** controls in both the training
screen and the pre-recording live-prayer screen. Before capture, choose the
actual pocket and an anonymous participant code such as `P01` (never a name).
The recorder freezes that context for the whole session and writes
`pocket_placement`, optional `participant_id`, and `device_model` into each row.
Controls are disabled during recording. Unspecified placement remains `unknown`;
old records are not assigned an invented pocket or participant.

When every local recording has participant metadata, training groups **all
recordings/pockets of one person together**. Mixing identified and unidentified
local recordings fails closed instead of risking leakage. Legacy all-unknown
datasets can still support session-isolated development experiments, not an
unseen-person accuracy claim.

## What >90% must mean

On a fresh, independently labelled complete-session test set, evaluate separately
for each supported pocket:

1. Prayer-session precision and recall above 90%.
2. Exact completed rak'ah-count accuracy above 90%, including missed prayers in
   the denominator, for 2-, 3-, and 4-rak'ah prayers.
3. Report false confirmed prayer sessions per hour of ordinary phone use.

Do not substitute overall window accuracy on a background-heavy dataset for
these outcomes. Keep all sessions from a test participant out of training when
claiming generalisation to new people. Existing local recordings do not carry
enough participant/placement metadata to establish that claim.

`deployment_quality.py` now requires classification accuracy strictly above 90%,
and, with public backgrounds, separately requires the local test domain to clear
that threshold. This is a safeguard, **not** an implemented or passed end-to-end
rak'ah/placement benchmark. That runner and labelled test corpus are still needed.

## Experiments completed, December 9, 2026

Same requested maximum epochs (60), seed 42, batch size 32, learning rate 0.0005,
stride 3, class balancing and augmentation factor 4:

| Development dataset | Local held-out accuracy | Combined accuracy | Epochs run |
| --- | ---: | ---: | ---: |
| Original local dataset | 0.3713 | 0.3713 | 17 |
| Original local + WISDM dynamic negatives | 0.3338645 | 0.4668 | 17 |
| Curated local dataset | 0.3907 | 0.3907 | 20 |
| Curated local + WISDM dynamic negatives | 0.4196816 | 0.6047 | 35 |

Compare public-vs-local runs **within** each dataset pair; curation changes the
available sessions and hence the split. These have now been inspected during
development and are not an untouched release test set. None clears the quality
gate, and none was copied into app assets or installed as a replacement model.
Subsequently the user explicitly requested the strongest available experiment for
diagnostic use; it was installed as **Experimental Model v3 in demoDebug only**,
not a validated production replacement. See `SALAH_EXPERIMENTAL_MODEL.md` for
version tracking, safety defaults and the later explicit test-effect opt-ins.
The original-dataset runs predate the new label-quality rejection; current loaders
intentionally exclude those suspect files rather than reproducing poisoned input.

Artifacts are in `training/salah_model/output/public_*_20261209_seed42/` (ignored
by Git). Each report records source provenance, configuration and trainer hash.
See `PUBLIC_MOTION_TRAINING.md` for reproducible imports and commands.

## Data problems found and protections added

The reviewed files with target counts of 2 and 4 rak'ahs contained no `SUJUD`
labels at all. They were marked reviewed but had zero manually edited windows;
the label distribution is not trustworthy evidence of those claimed prayers.
The raw files and previous `train_ready` output were preserved. New preparation
and loading reject these files pending a real review, without inventing labels.

The curated comparison dataset is `work/salah_training/clean_20261209/`.
To create a new one without replacing any existing training copy:

```bash
.venv-salah-public/bin/python training/salah_model/prepare_dataset.py \
  --output-dir work/salah_training/NEW_EXPERIMENT
```

Public imports stay out of local preparation and enter only through the verified
public loader. Static public activities remain available for false-positive
evaluation; they are not confused with reliable labels of Qiyam or Tashahhud.

## Next improvement priorities

1. **Correct ground truth:** record complete normal prayers, with independent
   timing/labels and known true rak'ah counts, in both supported pockets. Do not
   use the model's own uncorrected predictions as its training answers.
2. **Record context:** collect anonymous participant codes, placement, phone
   orientation, device model and recording/session IDs. Do not infer or backfill
   unknown placement labels for the old files.
3. **Diversity:** include different people, days, prayer speeds, clothing and
   pocket orientations. Keep a final participant-isolated test set untouched.
4. **Temporal recognition:** distinguish an ordered prayer cycle from a single
   ordinary bend. Validate two distinct prostrations before counting a complete
   rak'ah; do not silently guess a full count from one detected prostration.
5. **Train/evaluate deliberately:** compare orientation-robust temporal models
   against the present two-second CNN using validation data. Choose checkpoints
   with prayer-class performance in view, not just background-heavy accuracy.
6. **Live session safety:** test loss of confidence, `NOT_PRAYING`, inactivity,
   screen-off operation, and session completion. Sensor-only cues cannot prove
   the user's intention or identify an inaudible salaam with certainty.

The existing automatic session controller also needs this independent testing;
improving an offline classifier does not prove reliable real-time counting.

## Training-tools improvements, December 10, 2026

- Review no longer automatically runs the weak deployed classifier and presents
  agreement as the user's starting point. Analysis is optional and explicitly
  described as a clue, not ground truth.
- A shared Android/Python label-structure contract checks standing, bowing,
  returning upright, two prostrations separated by sitting, target cycle count
  and seated finish. Invalid complete-prayer labels cannot be confirmed.
- Review can split an overlong predicted segment at a real window boundary.
  Edits clear the explicit review acknowledgement and invalidate stale analysis.
- Draft saves preserve unfinished corrections but remain excluded from training,
  file readiness and posture totals. Full label saves use atomic writes; failure
  leaves the previous recording intact. Sensors and context metadata are retained.
- Training readiness distinguishes data coverage from model accuracy, shows
  pocket coverage, counts distinct known people rather than repeated files, and
  warns when identified and unknown recordings are mixed. Returning from review
  refreshes the recording list.
- Default causal windows use only past context with the target at the last
  window. Brief transitions need not occupy the entire two-second input. Gaps,
  session boundaries and person/pocket context boundaries are not stitched.
- Feature extraction is cached once per raw window instead of repeatedly
  extracting overlapping windows. The feature values and Android `[20, 30]`
  input contract are unchanged.
- Checkpoints, early stopping and learning-rate reduction use local validation
  macro-F1. No test predictions choose the checkpoint. Local test results are
  separately reported by pocket, with `null` accuracy for untested placements.
- New reports require both pocket conditions to clear the classification gates
  with held-out class coverage and participant-isolated local evaluation. This
  does not replace the still-needed end-to-end prayer/count benchmark.

The balanced-macro development experiment completed but did not improve local
accuracy (approximately 0.2648 versus the previous best development candidate's
0.4197). It was rejected, not deployed. A subsequent two-epoch causal run was a
pipeline smoke test only, not a validated accuracy result. These results do not
justify claiming 90% performance or replacing the installed model.

Verification: 11 Android tests and 31 Python tests passed for the recording,
review, atomic-save, source contracts, causal sequences and training metrics.
The updated APK contains training tools, not a replacement trained classifier.

## Further research leads, not imported training data

- [Prayer-Gait-Auth, arXiv:2608.26994](https://arxiv.org/abs/2608.26994)
  describes smartphone IMU prayer recordings from 95 participants in front trouser
  pockets, including gravity-relative orientation handling. Its reported AUC/EER
  measures **identity verification**, not our prayer/rak'ah accuracy. A public raw
  download and data-use license were not verified; the article's license alone
  does not license its participant recordings. No author was contacted.
- [SARM, Electronics 2019, 8(8), 881](https://doi.org/10.3390/electronics8080881)
  reports posture recognition from ten participants and three activity types,
  including trouser-pocket and upper-arm placements. Its overlapping-window
  ten-fold results are not proof of >90% unseen-person full-prayer counting or
  shirt/chest-pocket support. Raw data availability was not verified.
- [IHP-Salat](https://doi.org/10.5281/zenodo.23143840) is a Kinect skeleton dataset,
  not pocket accelerometer/gyroscope readings. It cannot be passed into our IMU
  model by inventing missing sensor channels.
