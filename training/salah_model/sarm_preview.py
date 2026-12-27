"""Train a debug-only SARM variant from provisional sensor-trace annotations.

No reviewed event manifest is implied. The verified sarm_events.py path is
separate. Indices below are 100 ms row offsets, selected by inspecting gravity
orientation, the bow/return and descent/sitting patterns in each recording.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import LeaveOneGroupOut

from sarm_events import event_features

DATA = Path(__file__).parent / "data"
# Non-overlapping, approximately twelve-second windows. Skip ambiguous cycles.
# Exclude ST at row 590 (958 ms gap) and STB at row 800 (13,047 ms span).
STARTS = {
    "train_ready/salah_reviewed_2rakah_20260729_065850_de1aab85.jsonl":
        {"ST": [60], "STB": [215, 710], "STP": [340, 830]},
    "review_pending/salah_live_3rakah_draft_20261212_183529_a8779db8.jsonl":
        {"ST": [80, 550, 670], "STB": [230, 1490], "STP": [350, 990, 1610]},
    "train_ready/salah_reviewed_4rakah_20260806_174642_85a8200d.jsonl":
        {"ST": [80, 675, 1610], "STB": [260, 795, 1270, 1730], "STP": [385, 915, 1390, 1850]},
}


def records():
    for file, events in STARTS.items():
        rows = [json.loads(line) for line in (DATA / file).read_text().splitlines()]
        used = set()
        for label, starts in events.items():
            for start in starts:
                segment = rows[start:start + 120]
                indices = set(range(start, start + 120))
                if used & indices or len(segment) != 120:
                    raise ValueError(f"Overlapping or incomplete segment {file} {start}")
                used.update(indices)
                yield label, segment
    for path in sorted((DATA / "train_ready").glob("salah_data_notpraying_*.jsonl")):
        rows = [json.loads(line) for line in path.read_text().splitlines()]
        if any(row["posture"] != "NOT_PRAYING" for row in rows):
            raise ValueError("Unexpected label in background recording")
        for start in range(0, len(rows) - 119, 60):
            yield "BACKGROUND", rows[start:start + 120]


def samples():
    for label, segment in records():
        sessions = {row["session_id"] for row in segment}
        if len(sessions) != 1:
            raise ValueError("Mixed source sessions")
        full = event_features(segment)
        if len(full) != 1:
            if label != "BACKGROUND":
                raise ValueError(f"Invalid event duration {label} {segment[0]['timestamp']}")
            continue
        # Simulate paired sensor drops without fabricating acceleration values.
        for count in (120, 90):
            indices = np.linspace(0, 119, count, dtype=int)
            maxima = [max(v for i in indices for v in segment[i][axis])
                      for axis in ("accel_x", "accel_y", "accel_z")]
            yield maxima, label, segment[0]["session_id"], count


def fit(x, y):
    return RandomForestClassifier(n_estimators=100, random_state=42, class_weight="balanced",
                                  max_depth=8, n_jobs=1).fit(x, y)


def train():
    x, y, groups, sizes = map(np.asarray, zip(*samples()))
    labels = ["BACKGROUND", "ST", "STB", "STP"]
    predicted = np.empty_like(y)
    for train_idx, test_idx in LeaveOneGroupOut().split(x, y, groups):
        if sorted(set(y[train_idx])) != labels:
            raise ValueError("Missing class in held-out split")
        predicted[test_idx] = fit(x[train_idx], y[train_idx]).predict(x[test_idx])
    report = {"annotations": "provisional, not human verified", "sessions": len(set(groups)),
              "split": "leave one session out", "labels": labels}
    for count in (120, 90):
        select = sizes == count
        report[str(count)] = {
            "confusion": confusion_matrix(y[select], predicted[select], labels=labels).tolist(),
            "metrics": classification_report(y[select], predicted[select], output_dict=True, zero_division=0)}
    forest = fit(x, y)
    trees = []
    for estimator in forest.estimators_:
        tree = estimator.tree_
        trees.append({"left": tree.children_left.tolist(), "right": tree.children_right.tolist(),
                      "feature": tree.feature.tolist(), "threshold": tree.threshold.tolist(),
                      "values": tree.value[:, 0, :].tolist()})
    model = {"format": "sarm_preview_v1", "labels": forest.classes_.tolist(), "trees": trees}
    report["parity"] = [{"input": row.tolist(), "scores": scores.tolist()}
                        for row, scores in zip(x[:3], forest.predict_proba(x[:3]))]
    return model, report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    args = parser.parse_args()
    model, report = train()
    with args.report.open("x") as out:
        json.dump(report, out, indent=2, allow_nan=False)
    with args.model.open("x") as out:
        json.dump(model, out, separators=(",", ":"), allow_nan=False)
