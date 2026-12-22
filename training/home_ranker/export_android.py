"""Package only ranked local IDs and source fingerprints in the demoDebug variant."""
import hashlib
import json
from pathlib import Path

from semantic import INDEX, corpus
from train import digest


def android_id(ref):
    if ref.startswith("b") and ref[1:].isdigit():
        return "sahih_bukhari-" + ref[1:]
    if ref.startswith("q") and ref[1:].replace(":", "").isdigit():
        return "quran-" + ref[1:].replace(":", "-")
    name, number = ref.split(":")
    if name == "quranic_duas":
        return None
    if name == "fortress_of_the_muslim":
        name = "fortress-dua"
    return f"{name}-{number}"


def main():
    records, hashes = corpus()
    audit = json.loads((INDEX / "audit.json").read_text())
    for name in ("rankings.json", "index.json"):
        if digest(INDEX / name) != audit["artifacts"][name]:
            raise ValueError(f"Unaudited {name}")
    if hashes != json.loads((INDEX / "index.json").read_text())["sources"]:
        raise ValueError("Source revision changed")
    ranks = json.loads((INDEX / "rankings.json").read_text())
    fingerprints = {ref: hashlib.sha256(text.encode()).hexdigest() for ref, _, text in records}
    lines = []
    for key, candidates in ranks.items():
        for ref, cosine, _ in candidates:
            if cosine < 0.45 and key not in {"guidance/morning", "guidance/evening", "guidance/bedtime"}:
                continue
            item = android_id(ref)
            if item:
                lines.append(f"{key}\t{item}\t{fingerprints[ref]}\n")
    if len({line.split("\t")[0] for line in lines}) != len(ranks):
        raise ValueError("Missing home intent")
    output = Path("app/src/demoDebug/assets/home_semantic.tsv")
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("".join(lines), encoding="utf-8")
    print(len(lines), digest(output))


if __name__ == "__main__":
    main()
