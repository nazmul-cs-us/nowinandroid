"""Quality gate for a separately collected, independently adjudicated evaluation."""

import argparse
import csv
import json
from math import sqrt
from pathlib import Path

TILES = ("prayer", "salah", "reading", "qibla", "guidance")


def lower(correct, total):
    # One-sided Wilson bound, Bonferroni-adjusted for five tiles at family alpha .05.
    if not total:
        return 0.0
    z = 2.326347874
    p = correct / total
    return (
        p
        + z * z / (2 * total)
        - z * sqrt(p * (1 - p) / total + z * z / (4 * total * total))
    ) / (1 + z * z / total)


def assess(rows):
    seen = set()
    stats = {
        t: {"n": 0, "shown": 0, "correct": 0, "expected": 0, "served": 0, "unsafe": 0}
        for t in TILES
    }
    for row in rows:
        case = row["scenario_id"].strip()
        if not case or case in seen or not row["reviewer"].strip():
            raise ValueError("Missing reviewer or invalid scenario ID")
        seen.add(case)
        s = stats[row["tile"]]
        decision = row["verdict"]
        if decision not in {
            "relevant",
            "irrelevant",
            "correct_abstention",
            "missed",
            "unsafe",
        }:
            raise ValueError("Missing or unknown verdict")
        shown = bool(row["selected_id"].strip())
        if shown != (decision in {"relevant", "irrelevant", "unsafe"}):
            raise ValueError("Verdict does not match output")
        s["n"] += 1
        s["shown"] += shown
        s["correct"] += decision == "relevant"
        s["expected"] += decision != "correct_abstention"
        s["served"] += shown
        s["unsafe"] += decision == "unsafe"
    for s in stats.values():
        s["precision"] = s["correct"] / s["shown"] if s["shown"] else None
        s["coverage"] = s["served"] / s["expected"] if s["expected"] else 0.0
        s["lower_bound"] = lower(s["correct"], s["shown"])
        s["passed"] = (
            s["n"] >= 2000
            and s["lower_bound"] >= 0.99
            and s["coverage"] >= 0.90
            and not s["unsafe"]
        )
    return {"eligible": all(x["passed"] for x in stats.values()), "tiles": stats}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("reviewed", type=Path)
    with parser.parse_args().reviewed.open(encoding="utf-8-sig", newline="") as f:
        result = assess(csv.DictReader(f))
    print(json.dumps(result, indent=2))
    raise SystemExit(0 if result["eligible"] else 1)
