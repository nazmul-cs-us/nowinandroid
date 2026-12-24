# SARM shadow model

The existing CNN remains the only model that can participate in the normal
recognition path. A separately trained SARM forest can run alongside it in
debug builds as a diagnostic shadow. It never controls prayer state, rak'ah
counts, notifications, Do Not Disturb, or recording labels.

The Salah Training Lab's **SARM research capture** records separate raw clips for
ST, STB, and STP; see [`SARM_DATA_COLLECTION.md`](SARM_DATA_COLLECTION.md). Those
participant-selected labels remain pending until independent review.

`training/salah_model/sarm_events.py` requires a JSON manifest of independently
verified `ST`, `STB`, and `STP` event intervals. The source JSONL files retain
their raw accelerometer arrays and session IDs; do not relabel isolated posture
windows or model predictions as verified events. See the script docstring for
the manifest schema. Evaluate and export a research artifact using new paths:

```sh
.venv-salah-public/bin/python training/salah_model/sarm_events.py \
  --manifest /path/to/verified-events.json \
  --report /path/to/new-report.json \
  --shadow-model /path/to/new-sarm-shadow-model.json
```

Only after reviewing the report, place a copy at
`app/src/demoDebug/assets/sarm_shadow_model.json` for a debug build. No SARM
weights are bundled by default. The diagnostic log reports `sarm_shadow` and
the 12-second feature maxima; absence of the asset reports `no_model`. An
invalid asset is ignored. Release builds cannot load the shadow model.

The paper's three-class model has no non-prayer category and does not count
rak'ahs. The model is trained on all supplied events after the session-isolated
cross-validation report; therefore the report is not an independent release
test, and neither its numbers nor shadow predictions establish accuracy.
