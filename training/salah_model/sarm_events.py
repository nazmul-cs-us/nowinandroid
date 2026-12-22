"""Offline SARM event-classification experiment, not a live prayer detector.

Event manifest example: {"events": [{"file": "capture.jsonl", "session_id": "s1",
"label": "ST", "start_ms": 1000, "end_ms": 15000, "human_verified": true}]}.
Labels ST, STB and STP are the standing, standing-to-bowing and
standing-to-prostration events defined by Ahmad et al. They must be independently
annotated: an isolated RUKU or SUJUD posture is not an event label.
"""

import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import GroupKFold

LABELS = ("ST", "STB", "STP")
WINDOW = 120
STRIDE = 60


def event_features(rows):
    """12 s, 50%-overlapping windows of three-axis 50 Hz acceleration maxima."""
    rows = sorted(rows, key=lambda row: row["timestamp"])
    segments = []
    current = []
    for row in rows:
        if current and not 0 < row["timestamp"] - current[-1]["timestamp"] <= 400:
            segments.append(current)
            current = []
        for axis in ("accel_x", "accel_y", "accel_z"):
            values = row.get(axis)
            if not isinstance(values, list) or len(values) != 5 or not np.isfinite(values).all():
                raise ValueError("Each accelerometer window must have three finite five-sample axes")
        current.append(row)
    segments.append(current)
    result = []
    for segment in segments:
        for start in range(0, len(segment) - WINDOW + 1, STRIDE):
            window = segment[start:start + WINDOW]
            if not 11_000 <= window[-1]["timestamp"] - window[0]["timestamp"] <= 13_000:
                continue
            result.append([max(value for row in window for value in row[axis])
                           for axis in ("accel_x", "accel_y", "accel_z")])
    return np.asarray(result, dtype=np.float32).reshape(-1, 3)


def load_events(manifest_path):
    manifest_path = Path(manifest_path)
    manifest = json.loads(manifest_path.read_text())
    events = manifest.get("events")
    if not isinstance(events, list) or not events:
        raise ValueError("Manifest must contain independently annotated events")
    source_cache, intervals = {}, {}
    features, labels, groups = [], [], []
    for event in events:
        if event.get("human_verified") is not True or event.get("label") not in LABELS:
            raise ValueError("Each event needs a verified ST, STB or STP label")
        session = event.get("session_id")
        start, end = event.get("start_ms"), event.get("end_ms")
        if not isinstance(session, str) or not session or not isinstance(start, int) or not isinstance(end, int) or start >= end:
            raise ValueError("Each event needs a session ID and valid millisecond interval")
        source = (manifest_path.parent / event["file"]).resolve()
        # All intervals from the same file must be non-overlapping, and all
        # segments from that file must share one split group.
        for old_start, old_end, old_session in intervals.get(source, []):
            if old_session != session or max(start, old_start) < min(end, old_end):
                raise ValueError("Overlapping events or conflicting session IDs for the same file")
        intervals.setdefault(source, []).append((start, end, session))
        if source not in source_cache:
            with source.open() as handle:
                source_cache[source] = [json.loads(line) for line in handle if line.strip()]
        selected = [row for row in source_cache[source] if start <= row["timestamp"] < end]
        if not selected or any(row.get("session_id") != session for row in selected):
            raise ValueError("Event interval is empty or does not match the source session")
        x = event_features(selected)
        features.extend(x)
        labels.extend([event["label"]] * len(x))
        groups.extend([session] * len(x))
    return np.asarray(features, dtype=np.float32).reshape(-1, 3), np.asarray(labels), np.asarray(groups)


def evaluate(features, labels, groups):
    if len(set(groups)) < 2 or set(labels) != set(LABELS):
        raise ValueError("Need 12-second examples of all three labels from at least two sessions")
    predicted = np.empty(len(labels), dtype=object)
    folds = []
    for train, test in GroupKFold(n_splits=min(5, len(set(groups)))).split(features, labels, groups):
        missing = sorted(set(LABELS) - set(labels[train]))
        if missing:
            raise ValueError(f"Training fold lacks event classes: {missing}")
        model = RandomForestClassifier(n_estimators=100, random_state=42, n_jobs=1)
        model.fit(features[train], labels[train])
        predicted[test] = model.predict(features[test])
        folds.append({"training_sessions": len(set(groups[train])), "test_sessions": len(set(groups[test]))})
    return {"features": "axis-wise maximum", "window_seconds": 12, "overlap": 0.5,
            "event_labels": list(LABELS), "split": "session-isolated",
            "windows": len(labels), "folds": folds,
            "classification": classification_report(labels, predicted, labels=list(LABELS), output_dict=True, zero_division=0),
            "confusion_matrix": confusion_matrix(labels, predicted, labels=list(LABELS)).tolist(),
            "limitations": ["No non-prayer class", "Not a live rak'ah counter", "Session isolation is not participant isolation"]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--report", required=True, help="New output path; existing files are not overwritten")
    parser.add_argument("--shadow-model", help="Optional new research-only Android shadow model JSON")
    args = parser.parse_args()
    features, labels, groups = load_events(args.manifest)
    report = evaluate(features, labels, groups)
    with Path(args.report).open("x") as out:
        json.dump(report, out, indent=2)
        out.write("\n")
    print(f"Wrote {args.report}")
    if args.shadow_model:
        # This model is diagnostic only. It has no negative class and cannot
        # be used to make prayer-detection or rak'ah-counting decisions.
        forest = RandomForestClassifier(n_estimators=100, random_state=42, n_jobs=1)
        forest.fit(features, labels)
        trees = []
        for estimator in forest.estimators_:
            tree = estimator.tree_
            trees.append({"left": tree.children_left.tolist(), "right": tree.children_right.tolist(),
                          "feature": tree.feature.tolist(), "threshold": tree.threshold.tolist(),
                          "values": tree.value[:, 0, :].tolist()})
        model = {"format": "sarm_shadow_v1", "labels": forest.classes_.tolist(), "trees": trees}
        with Path(args.shadow_model).open("x") as out:
            json.dump(model, out, separators=(",", ":"), allow_nan=False)
        print(f"Wrote diagnostic-only shadow model {args.shadow_model}")


if __name__ == "__main__":
    main()
