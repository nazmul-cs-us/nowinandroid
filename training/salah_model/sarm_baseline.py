"""Offline SARM-inspired posture baseline; not an implementation of a rak'ah counter.

The SARM paper uses 12-second accelerometer windows, 50% overlap, and random
forests over maximum values. Its activity labels describe entire movement
events, whereas our labels describe individual postures. We do not silently
claim that one label set is equivalent to the other.
"""

import argparse
import json
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import GroupKFold

from feature_engineering import load_jsonl_files

LABELS = ("QIYAM", "RUKU", "SUJUD", "NOT_PRAYING")
WINDOW = 120  # 100 ms windows: 12 seconds, 600 raw accelerometer samples
STRIDE = 60
MAX_GAP_MS = 400


def build_windows(samples):
    """Create same-label contiguous windows, retaining session/participant grouping."""
    by_session = defaultdict(list)
    for row in samples:
        by_session[row["session_id"]].append(row)
    participants = {row.get("participant_id") for row in samples}
    if None in participants and len(participants) > 1:
        raise ValueError("Cannot safely mix recordings with and without participant IDs")
    use_participants = bool(participants and None not in participants)
    features, labels, groups = [], [], []
    for session, rows in sorted(by_session.items()):
        rows.sort(key=lambda row: row["timestamp"])
        identities = {row.get("participant_id") for row in rows}
        if len(identities) != 1:
            raise ValueError("A session cannot contain multiple participant identities")
        group = next(iter(identities)) if use_participants else session
        # End segments on any label change or sensor discontinuity. Do not join
        # distant samples or fill transitions with fabricated sensor readings.
        segment = []

        def emit():
            if not segment or segment[0]["posture"] not in LABELS:
                return
            for start in range(0, len(segment) - WINDOW + 1, STRIDE):
                window = segment[start:start + WINDOW]
                elapsed = window[-1]["timestamp"] - window[0]["timestamp"]
                if not 11_000 <= elapsed <= 13_000:
                    continue
                values = np.array([[value for row in window for value in row[axis]]
                                   for axis in ("accel_x", "accel_y", "accel_z")])
                features.append(np.max(values, axis=1))
                labels.append(window[0]["posture"])
                groups.append(group)

        for row in rows:
            if segment and (row["posture"] != segment[-1]["posture"] or
                            not 0 < row["timestamp"] - segment[-1]["timestamp"] <= MAX_GAP_MS):
                emit()
                segment = []
            segment.append(row)
        emit()
    return np.asarray(features, dtype=np.float32).reshape(-1, 3), np.asarray(labels), np.asarray(groups), use_participants


def evaluate(features, labels, groups, *, seed=42):
    """Out-of-group predictions; folds with absent training classes are reported."""
    unique = np.unique(groups)
    if len(unique) < 2:
        raise ValueError("At least two independent groups with 12-second windows are required")
    predictions = np.empty(len(labels), dtype=object)
    folds = []
    for train, test in GroupKFold(n_splits=min(5, len(unique))).split(features, labels, groups):
        train_groups, test_groups = set(groups[train]), set(groups[test])
        assert not train_groups & test_groups
        model = RandomForestClassifier(n_estimators=100, random_state=seed, class_weight="balanced", n_jobs=1)
        model.fit(features[train], labels[train])
        predictions[test] = model.predict(features[test])
        folds.append({"train_groups": len(train_groups), "test_groups": len(test_groups),
                      "missing_train_classes": sorted(set(LABELS) - set(labels[train])),
                      "test_windows": len(test)})
    return {"windows": len(labels), "groups": len(unique), "class_windows": dict(Counter(labels)),
            "folds": folds, "classification": classification_report(labels, predictions, labels=list(LABELS),
                output_dict=True, zero_division=0),
            "confusion_matrix_labels": list(LABELS),
            "confusion_matrix": confusion_matrix(labels, predictions, labels=list(LABELS)).tolist()}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", required=True)
    parser.add_argument("--report", required=True, help="New JSON report path; never overwrites")
    args = parser.parse_args()
    samples = load_jsonl_files(args.data_dir)
    x, y, groups, participants = build_windows(samples)
    report = evaluate(x, y, groups)
    report.update({"method": "SARM-inspired maximum-per-axis random forest",
        "source": "https://doi.org/10.3390/electronics8080881",
        "window_seconds": 12, "overlap": 0.5,
        "grouping": "participant" if participants else "session; participant identity unknown",
        "limitations": ["Posture labels are not the paper's event labels", "Not a live or rak'ah-count evaluation",
                        "Existing evaluation groups have been inspected in development; not an untouched release test"]})
    with Path(args.report).open("x") as out:
        json.dump(report, out, indent=2)
        out.write("\n")
    print(f"Wrote {args.report}: {report['windows']} windows across {report['groups']} groups")
    print(f"Macro F1: {report['classification']['macro avg']['f1-score']:.3f}")


if __name__ == "__main__":
    main()
