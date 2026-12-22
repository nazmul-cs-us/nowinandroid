"""Audit the portable score table without loading the base model."""

import argparse
import hashlib
import itertools
import json
import math
from collections import Counter
from pathlib import Path

from train import FINAL, RULES, context_scores, digest, rows


def select(options, k, scores, excluded=()):
    """Return an original eligible ID, abstaining on missing, negative or tied evidence."""
    eligible = [
        (scores[ref][k], ref)
        for ref in options
        if ref in scores
        and ref not in excluded
        and scores[ref][k] is not None
        and scores[ref][k] > 0
    ]
    eligible.sort(reverse=True)
    if not eligible or (len(eligible) > 1 and eligible[0][0] == eligible[1][0]):
        return None
    return eligible[0][1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--root", type=Path, default=Path("build/recommendation-v4/sources")
    )
    parser.add_argument(
        "--manifest", type=Path, default=Path("app/src/main/assets/manifest.json")
    )
    parser.add_argument(
        "--out", type=Path, default=Path("build/recommendation-v4/revision3")
    )
    args = parser.parse_args()
    manifest = json.loads(args.manifest.read_text())
    report = json.loads((args.out / "evaluation.json").read_text())
    assert json.loads((args.out / "intents.json").read_text()) == list(RULES)
    hashes = {}
    refs = set()
    relevant = {r for _, *options in FINAL for r in options}
    tables = {"neural": {}, "rules_only": {}, "combined": {}}
    with (args.out / "scores.jsonl").open() as stream:
        for line, (source, _, text) in zip(
            stream, rows(args.root, manifest, hashes), strict=True
        ):
            ref, checksum, scores, filtered = json.loads(line)
            assert source == ref and ref not in refs
            refs.add(ref)
            assert checksum == hashlib.sha256(text.encode()).hexdigest()
            assert len(scores) == len(filtered) == len(RULES) and all(
                map(math.isfinite, scores)
            )
            expected = context_scores(text, scores)
            assert all(
                (a is b) if a is None or b is None else abs(a - b) < 1e-5
                for a, b in zip(expected, filtered)
            )
            if ref in relevant:
                tables["neural"][ref] = scores
                tables["rules_only"][ref] = context_scores(text, [0.0] * len(RULES))
                tables["combined"][ref] = filtered
    assert hashes == report["source_hashes"] and relevant <= refs
    assert len(refs) == sum(report["partitions"].values())
    summary = {
        "records_verified": len(refs),
        "files": {
            n: digest(args.out / n)
            for n in ("scores.jsonl", "head.pt", "intents.json", "evaluation.json")
        },
    }
    for kind, table in tables.items():
        counts = Counter()
        for intent, *options in FINAL:
            k = list(RULES).index(intent)
            results = {
                select(order, k, table) for order in itertools.permutations(options)
            }
            assert len(results) == 1
            result = results.pop()
            assert result is None or result in options
            assert select(options, k, table, excluded=options) is None
            if result:
                assert select(options, k, table, excluded=[result]) != result
            counts[
                "abstain"
                if result is None
                else "correct"
                if result == options[0]
                else "wrong"
            ] += 1
        summary[kind] = dict(counts)
    print(json.dumps(summary, indent=2))
    (args.out / "audit.json").write_text(json.dumps(summary, indent=2) + "\n")


if __name__ == "__main__":
    main()
