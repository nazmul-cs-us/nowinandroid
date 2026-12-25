"""Create unverified SARM event-boundary proposals from posture recordings.

These are navigation hints for human review, not training labels. Predictions,
draft labels, and unclassified gaps must not be represented as ground truth.
"""
import argparse
import json
from itertools import groupby
from pathlib import Path


def proposals(rows, source):
    if not rows:
        raise ValueError("Recording is empty")
    if len({row.get("session_id") for row in rows}) != 1:
        raise ValueError("Recording must contain exactly one session")
    if any(b["timestamp"] <= a["timestamp"] for a, b in zip(rows, rows[1:])):
        raise ValueError("Recording timestamps must be strictly increasing")
    session = rows[0]["session_id"]
    origin, limit = rows[0]["timestamp"], rows[-1]["timestamp"] + 1
    segments = []
    for key, items in groupby(rows, key=lambda row: (row.get("posture"), row.get("label_source"))):
        segment = list(items)
        segments.append({"label": key[0], "source": key[1], "start": segment[0]["timestamp"],
                         "end": segment[-1]["timestamp"] + 1})
    result = []

    def add(label, start, end, reason):
        start, end = max(origin, start), min(limit, end)
        if end <= start:
            return
        result.append({"file": str(Path(source).resolve()), "session_id": session, "label": label,
                       "start_ms": start, "end_ms": end, "human_verified": False,
                       "relative_start_seconds": round((start - origin) / 1000, 1),
                       "relative_end_seconds": round((end - origin) / 1000, 1),
                       "proposed_from": reason,
                       "warning": "Unverified proposal; confirm actual movement and resolve overlaps before training"})

    for segment in segments:
        # Ignore provisional model output and unclassified rows entirely when
        # proposing a label. Unknown intervals can still lie inside an event.
        if segment["source"] not in ("review_draft", "human_reviewed"):
            continue
        if segment["label"] == "QIYAM" and segment["end"] - segment["start"] >= 12_000:
            add("ST", segment["start"], segment["end"], "standing segment")
        elif segment["label"] == "RUKU":
            add("STB", segment["start"] - 6_000, segment["end"] + 6_000, "bow with provisional 6-second margins")
        elif segment["label"] == "GOING_TO_SUJUD":
            add("STP", segment["start"] - 6_000, segment["end"] + 12_000, "descent with provisional margins")
    return {"events": result, "status": "draft_only", "source_labels_verified": False,
            "note": "All events are unverified and may overlap. Do not train until a person independently checks labels and boundaries."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--recording", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    with open(args.recording) as handle:
        rows = [json.loads(line) for line in handle if line.strip()]
    draft = proposals(rows, args.recording)
    with Path(args.output).open("x") as output:
        json.dump(draft, output, indent=2)
        output.write("\n")
    print(f"Wrote {len(draft['events'])} unverified proposals to {args.output}")


if __name__ == "__main__":
    main()
