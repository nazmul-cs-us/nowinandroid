"""Verify the exported recommendation IDs and simulation without supplying relevance labels."""

import csv
import hashlib
import json
from collections import Counter
from datetime import date

from retrieve import eligible, routine_chapters
from semantic import INDEX, corpus
from train import digest, normalize


def audit():
    data, hashes = corpus()
    records = {ref: (collection, text) for ref, collection, text in data}
    index = json.loads((INDEX / "index.json").read_text())
    if index["sources"] != hashes or index["sha256"] != digest(INDEX / "passages.pt"):
        raise ValueError("Source or index checksum mismatch")
    chapters = routine_chapters()
    ranks = json.loads((INDEX / "rankings.json").read_text())
    pairs = set()
    for name, ranking in ranks.items():
        tile, intent = name.split("/")
        for ref, _, _ in ranking:
            collection, text = records[ref]
            if (name, ref) in pairs or not eligible(
                tile, intent, collection, text, chapters.get(ref)
            ):
                raise ValueError(f"Duplicate or ineligible record {name} {ref}")
            pairs.add((name, ref))
    report = json.loads((INDEX / "fit.json").read_text())
    checks = report["qibla_route"]
    if len(checks) != 2 or any(c["preferred"] != c["selected"] for c in checks):
        raise ValueError("Qibla routing regression")
    seen = set()
    scenarios = set()
    expected = set()
    counts = Counter()
    for line in (INDEX / "scenarios.jsonl").read_text().splitlines():
        row = json.loads(line)
        day, tile, ref = row["day"], row["tile"], row["selected"]
        if (day, tile) in scenarios:
            raise ValueError("Duplicate scenario")
        scenarios.add((day, tile))
        if row["intent"] == "friday" and date.fromisoformat(day).weekday() != 4:
            raise ValueError("Wrong weekday")
        if row["empty_pool"]:
            counts["empty"] += 1
            if ref:
                raise ValueError("Result for an empty pool")
        if not ref:
            continue
        counts["shown"] += 1
        collection, text = records[ref]
        if (day, ref) in seen or ref in row["excluded"]:
            raise ValueError("Duplicate or blocked record")
        seen.add((day, ref))
        if tile == "reading":
            if ref != row["resume"]:
                raise ValueError("Changed resume position")
            continue
        if row["offline_subset"] and collection not in {
            "quran",
            "sahih_bukhari",
            "fortress_of_the_muslim",
        }:
            raise ValueError("Offline source unavailable")
        if (tile + "/" + row["intent"], ref) not in pairs:
            raise ValueError("Not in ranking")
        if any(
            normalize(records[r][1]) == normalize(text) for r in row["recently_read"]
        ):
            raise ValueError("Repeated passage")
        expected.add((tile, row["intent"], ref))
    with (INDEX / "review.csv").open(encoding="utf-8-sig", newline="") as f:
        for item in csv.DictReader(f):
            ref = item["local_reference"]
            expected.remove((item["tile"], item["intent"], ref))
            collection, text = records[ref]
            if (collection, text) != (
                item["collection"],
                item["original_english_text"],
            ) or hashlib.sha256(text.encode()).hexdigest() != item["text_sha256"]:
                raise ValueError("Review record differs from original")
    if expected or len(scenarios) != 10000 or counts["empty"] != 500:
        raise ValueError("Incomplete audit")
    result = {
        "ranked_pairs": len(pairs),
        "scenarios": len(scenarios),
        **counts,
        "qibla_route": checks,
        "artifacts": {
            p.name: digest(p)
            for p in sorted(INDEX.iterdir())
            if p.is_file() and p.name != "audit.json"
        },
    }
    (INDEX / "audit.json").write_text(json.dumps(result, indent=2) + "\n")
    print(len(pairs), len(scenarios), counts, checks)


if __name__ == "__main__":
    audit()
