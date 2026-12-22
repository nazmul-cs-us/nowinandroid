"""Exercise routing invariants. Never count a synthetic invariant as a human relevance label."""

import csv
import hashlib
import json
import random
from collections import Counter
from datetime import date, timedelta

from retrieve import GUIDANCE, PRAYERS, options
from semantic import INDEX, corpus
from train import FRIDAY, PATTERNS, normalize

TILES = ("prayer", "salah", "reading", "qibla", "guidance")
# Experimental cutoff on raw cosine, not a probability.
CUTOFF = 0.45


def select(ranking, blocked, available, prior_text, records, cutoff=CUTOFF):
    for ref, similarity, _ in ranking:
        if ref in blocked or ref not in available or similarity < cutoff:
            continue
        if normalize(records[ref][1]) in prior_text:
            continue
        return ref
    return None


def resume(surah, ayah, blocked, available):
    ref = f"q{surah}:{ayah}"
    return ref if ref in available and ref not in blocked else None


def run():
    data, hashes = corpus()
    if hashes != json.loads((INDEX / "index.json").read_text())["sources"]:
        raise ValueError("Corpus changed")
    records = {r: (c, t) for r, c, t in data}
    ranks = json.loads((INDEX / "rankings.json").read_text())
    verses = [r for r, c, t in data if c == "quran"]
    rng = random.Random(20121222)
    rng.shuffle(verses)
    summary = {}
    review = {}
    prayer_sources = {}
    with (INDEX / "scenarios.jsonl").open("w") as output:
        for tile in TILES:
            stats = Counter()
            for i in range(2000):
                day = date(2026, 1, 1) + timedelta(days=i)
                prayer = PRAYERS[i % 5]
                if prayer == "dhuhr" and day.weekday() == 4:
                    prayer = "friday"
                intent = (
                    prayer
                    if tile in ("salah", "prayer")
                    else list(GUIDANCE)[i % 4]
                    if tile == "guidance"
                    else tile
                )
                key = tile + "/" + intent
                # Each tile has 100 explicit empty-pool checks, spread across contexts.
                no_match = (i * 37) % 2000 < 100
                target = verses[i] if tile == "reading" else None
                pool = ranks[key] if not target else [[target, 1.0, 1.0]]
                allowed = set() if no_match else {r for r, _, _ in pool}
                # Vary offline availability, dismissals and recent reads independently.
                if not target and i % 3 == 0:
                    allowed = {
                        r
                        for r in allowed
                        if records[r][0]
                        in ("quran", "sahih_bukhari", "fortress_of_the_muslim")
                    }
                previous = (
                    [r for r, _, _ in pool[: rng.randrange(13)]] if not target else []
                )
                if tile == "salah" and i in prayer_sources:
                    previous.append(prayer_sources[i])
                prior_text = {normalize(records[r][1]) for r in previous}
                blocked = set(previous)
                if not target and i % 2 and pool:
                    blocked.add(pool[rng.randrange(min(20, len(pool)))][0])
                result = (
                    resume(*target[1:].split(":"), blocked, allowed)
                    if target
                    else select(
                        pool,
                        blocked,
                        allowed,
                        prior_text,
                        records,
                        # Exact chapter constraints establish routine membership independently of wording.
                        cutoff=-1.0
                        if tile == "guidance" and intent != "midday"
                        else CUTOFF,
                    )
                )
                if tile == "prayer" and result:
                    prayer_sources[i] = result
                stats["cases"] += 1
                if no_match:
                    stats["empty_pool"] += 1
                if result is not None:
                    stats["shown"] += 1
                    collection, text = records[result]
                    if (
                        no_match
                        or result not in allowed
                        or result in blocked
                        or normalize(text) in prior_text
                    ):
                        raise ValueError("Unavailable, dismissed or repeat source")
                    if target and result != target:
                        raise ValueError("Resume changed")
                    if tile == "salah" and collection in (
                        "quran",
                        "fortress_of_the_muslim",
                        "quranic_duas",
                    ):
                        raise ValueError("Wrong type")
                    if (
                        tile in ("prayer", "salah")
                        and day.weekday() != 4
                        and PATTERNS[FRIDAY].search(text)
                    ):
                        raise ValueError("Friday-only passage on weekday")
                    if not target:
                        review[(key, result)] = [
                            tile,
                            intent,
                            options(tile, intent),
                            collection,
                            result,
                            text,
                            hashlib.sha256(text.encode()).hexdigest(),
                        ]
                elif not no_match:
                    stats["abstained_with_pool_requested"] += 1
                print(
                    json.dumps(
                        {
                            "tile": tile,
                            "day": str(day),
                            "intent": intent,
                            "empty_pool": no_match,
                            "recently_read": previous,
                            "excluded": sorted(blocked),
                            "offline_subset": not target and i % 3 == 0,
                            "resume": target,
                            "selected": result,
                        }
                    ),
                    file=output,
                )
            summary[tile] = {
                **stats,
                "coverage_when_requested": round(
                    stats["shown"] / (stats["cases"] - stats["empty_pool"]), 4
                ),
            }
    items = list(review.values())
    rng.shuffle(items)
    with (INDEX / "review.csv").open("w", newline="", encoding="utf-8-sig") as out:
        writer = csv.writer(out)
        writer.writerow(
            [
                "tile",
                "intent",
                "query",
                "collection",
                "local_reference",
                "original_english_text",
                "text_sha256",
                "relevant",
                "reviewer",
                "notes",
            ]
        )
        for row in items:
            writer.writerow(row + ["", "", ""])
    fits = json.loads((INDEX / "fit.json").read_text())
    checks = fits["contrast"]
    summary["diagnostics"] = {
        k: sum(c[k] == c["preferred"] for c in checks) for k in ("dense", "combined")
    }
    summary["diagnostics"]["cases"] = len(checks)
    summary["release"] = {
        "required_precision": 0.99,
        "independent_scenarios_required": 10000,
        "reviewed": 0,
        "eligible": False,
        "pending_unique_semantic_pairs": len(items),
        "reason": "No independent ratings. Synthetic cases test routing only.",
    }
    print(json.dumps(summary, indent=2))
    (INDEX / "benchmark.json").write_text(json.dumps(summary, indent=2) + "\n")


if __name__ == "__main__":
    run()
