"""Train a home recommendation head on frozen Deenly Qwen token embeddings."""

import argparse
import hashlib
import json
import random
import re
import sqlite3
from collections import Counter
from pathlib import Path

import torch
from safetensors import safe_open
from tokenizers import Tokenizer

# Weak supervision only. Source text is never used as a generated answer.
RULES = {
    "fajr": r"fajr|dawn prayer|morning prayer|prayer at dawn|subh",
    "dhuhr": r"zuhr|dhuhr|noon prayer|midday prayer",
    "asr": r"asr|afternoon prayer",
    "maghrib": r"maghrib|sunset prayer|evening prayer when the sun had set",
    "isha": r"(?<!a['’`])isha|late evening prayer",
    "friday": r"fridays?|jumu'?ah?|jummah",
    "salah": r"prostrat\w*|rak'?a\w*|bowing|iqama\w*|adhan|ablution|wudu|prayer rows",
    "reading": r"recit\w*|memorize\w*|learn the qur'?an",
    "qibla": r"qibla\w*|direction of prayer|fac(?:e|ing).{0,60}(?:ka'?ba\w*|masjid al.haram|sacred mosque)",
    "guidance": r"forgiv\w*|merciful|mercy|remembrance|guide us|supplicat\w*|guidance|remember allah",
}
# Manual, subjective contrast checks. First ID is preferred. Local DB IDs, not publisher numbers.
CASES = [
    ("fajr", "b565", "b1037", "b856"),
    ("fajr", "b1146", "b556", "b541"),
    ("dhuhr", "b530", "b547", "b565"),
    ("dhuhr", "b528", "b556", "b541"),
    ("asr", "b541", "b547", "b565"),
    ("asr", "b540", "b556", "b528"),
    ("maghrib", "b547", "b556", "b565"),
    ("maghrib", "b977", "b541", "b530"),
    ("isha", "b556", "b547", "b565"),
    ("isha", "b552", "b541", "b530"),
    ("friday", "b856", "b565", "b541"),
    ("friday", "q62:9", "q4:103", "q17:78"),
    ("salah", "b621", "b4820", "b5013"),
    ("salah", "b1170", "b5034", "b5017"),
    ("reading", "q73:4", "q13:28", "q2:149"),
    ("reading", "b4820", "b541", "b620"),
    ("reading", "q16:98", "q2:152", "q20:14"),
    ("qibla", "q2:149", "b379", "b1172"),
    ("qibla", "b399", "b380", "b1000"),
    ("qibla", "q2:150", "q2:152", "q4:103"),
    ("guidance", "q39:53", "b530", "q2:149"),
    ("guidance", "q13:28", "q73:4", "b620"),
    ("guidance", "q1:6", "b547", "b540"),
]
# Locked before the second fit. Never use these comparisons to choose weights or thresholds.
SECOND_PASS = [
    (intent, *(f"sahih_muslim:{i}" for i in ids))
    for intent, *ids in [
        ("fajr", 1443, 1926, 1306),
        ("fajr", 1615, 1348, 1931),
        ("dhuhr", 1300, 1280, 1315),
        ("asr", 1306, 1300, 1335),
        ("asr", 1315, 1348, 1300),
        ("maghrib", 1335, 1348, 1306),
        ("isha", 1348, 1698, 1622),
        ("friday", 1931, 1300, 1306),
        ("salah", 745, 1715, 6143),
        ("reading", 978, 745, 1300),
        ("qibla", 1082, 1960, 518),
        ("qibla", 1080, 4521, 1960),
        ("guidance", 1715, 745, 1306),
    ]
]
# Entire an-Nasa'i collection held out of this fit.
FINAL = [
    (intent, *(f"sunan_nasai:{i}" for i in ids))
    for intent, *ids in [
        ("fajr", 550, 1408, 510),
        ("fajr", 1770, 988, 571),
        ("dhuhr", 1118, 575, 989),
        ("asr", 510, 988, 550),
        ("maghrib", 988, 575, 1118),
        ("isha", 609, 788, 1661),
        ("friday", 1408, 1785, 575),
        ("salah", 1787, 1017, 1661),
        ("reading", 1017, 510, 1118),
        ("reading", 267, 1408, 571),
        ("qibla", 490, 1525, 2902),
        ("qibla", 747, 1525, 2902),
        ("guidance", 1049, 988, 575),
    ]
]
PATTERNS = [
    re.compile(r"\b(?:" + pattern + r")\b", re.IGNORECASE) for pattern in RULES.values()
]
FRIDAY = list(RULES).index("friday")


def digest(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def rows(root, manifest, hashes):
    keys = sorted(
        k
        for k in manifest["assets"]
        if k.startswith("databases/hadith/") and k.endswith(".db")
    )
    assert len(keys) == 10
    keys += ["databases/quran/quran" + suffix + ".db" for suffix in ("", "_bn", "_en")]
    keys += ["databases/fortress_of_the_muslim.db", "databases/quranic_duas.db"]
    verses = None
    for key in keys:
        path = root / Path(key).name
        hashes[key] = digest(path)
        if hashes[key] != manifest["assets"][key]["sha256"]:
            raise ValueError("Source mismatch: " + key)
        db = sqlite3.connect(path.resolve().as_uri() + "?mode=ro", uri=True)
        try:
            if "/hadith/" in key:
                prefix = "b" if path.stem == "sahih_bukhari" else path.stem + ":"
                for i, text in db.execute(
                    "SELECT id,text_plain FROM hadiths ORDER BY id"
                ):
                    if text and text.strip():
                        yield prefix + str(i), path.stem, text
            elif "/quran/" in key:
                texts = {
                    f"q{s}:{a}": t
                    for s, a, t in db.execute(
                        "SELECT surah_number,number_in_surah,text FROM ayahs ORDER BY surah_number,number_in_surah"
                    )
                    if t and t.strip()
                }
                assert (
                    len(texts) == 6236 and len({x.split(":")[0] for x in texts}) == 114
                )
                assert verses is None or verses == texts.keys()
                verses = texts.keys()
                if path.stem == "quran_en":
                    for ref, text in texts.items():
                        yield ref, "quran", text
            else:
                table = (
                    "invocations"
                    if path.stem.startswith("fortress")
                    else "quranic_duas"
                )
                for i, text in db.execute(
                    f"SELECT id,translation FROM {table} ORDER BY id"
                ):
                    if text and text.strip():
                        yield path.stem + ":" + str(i), path.stem, text
        finally:
            db.close()


def context_scores(text, logits):
    """Apply contextual filters separately so the neural metrics stay auditable."""
    flags = [bool(p.search(text)) for p in PATTERNS]
    result = [v + (4.0 if flag else 0.0) for v, flag in zip(logits, flags)]
    if flags[FRIDAY]:
        result[:5] = [None] * 5
    # A change of prayer direction is more relevant than an incidental mention.
    direction = re.search(
        r"turn(?:ed)?(?: your| their| thy| his)?(?: faces?)? (?:to|towards?) (?:the )?"
        r"(?:ka.?ba|qibla|al.?.?masjid al.haram|sacred mosque)|"
        r"change.{0,35}qibla|qibla.{0,35}chang|direction of prayer|"
        r"(?:ordered|commanded|directed).{0,55}(?:ka.?ba|qibla)",
        text,
        re.IGNORECASE | re.DOTALL,
    )
    if direction:
        result[list(RULES).index("qibla")] += 12.0
    return result


def normalize(text):
    text = re.sub(r"\ba[’`']isha", "aisha", text.lower())
    return " ".join(re.findall("[a-z]+", text))


def split(text, reserved):
    cleaned = normalize(text)
    if cleaned in reserved:
        return "challenge"
    bucket = int(hashlib.sha256(cleaned.encode()).hexdigest()[:8], 16) % 10
    return "test" if bucket == 0 else "validation" if bucket == 1 else "train"


def targets(text):
    labels = [int(p.search(text) is not None) for p in PATTERNS]
    if labels[FRIDAY]:
        labels[:5] = [0] * 5
    return labels


def features(texts, tokenizer, embeddings):
    # One vector per distinct word, with longer passages normalized by their length.
    words = [
        list(dict.fromkeys(normalize(t).split()))[:128] or ["unknown"] for t in texts
    ]
    vocab = sorted({w for row in words for w in row})
    ids = {w: i for i, w in enumerate(vocab)}
    encoded = tokenizer.encode_batch([" " + w for w in vocab], add_special_tokens=False)
    token_ids = [x.ids for x in encoded]
    offsets = torch.tensor([0] + [len(x) for x in token_ids]).cumsum(0)[:-1]
    vectors = torch.nn.functional.embedding_bag(
        torch.tensor([i for group in token_ids for i in group]),
        embeddings,
        offsets,
        mode="mean",
    )
    vectors = torch.nn.functional.normalize(vectors)
    return vectors, [[ids[w] for w in row] for row in words], vocab


def evaluate(scores, labels, indices):
    result = {}
    for k, name in enumerate(RULES):
        y = labels[indices, k]
        order = scores[indices, k].argsort(descending=True)
        found = y[order]
        precision = found.cumsum(0) / torch.arange(1, len(found) + 1)
        result[name] = {
            "positive_count": int(y.sum()),
            "average_precision": round(
                float((precision * found).sum() / y.sum().clamp_min(1)), 4
            ),
        }
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--root", type=Path, default=Path("build/recommendation-v4/sources")
    )
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=Path("build/knowledge-model/deenly-knowledge-v6-trained/merged"),
    )
    parser.add_argument(
        "--manifest", type=Path, default=Path("app/src/main/assets/manifest.json")
    )
    parser.add_argument(
        "--out", type=Path, default=Path("build/recommendation-v4/revision3")
    )
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    torch.manual_seed(42)
    torch.set_num_threads(4)
    hashes = {}
    records = list(rows(args.root, json.loads(args.manifest.read_text()), hashes))
    refs = {r: i for i, (r, _, _) in enumerate(records)}
    assert len(refs) == len(records)
    reserved = {
        normalize(records[refs[r]][2])
        for _, *choices in CASES + SECOND_PASS
        for r in choices
    }
    unseen = {
        normalize(t) for _, collection, t in records if collection == "sunan_nasai"
    }
    partitions = [
        "unseen_collection" if normalize(t) in unseen else split(t, reserved)
        for _, _, t in records
    ]
    labels = torch.tensor([targets(t) for _, _, t in records], dtype=torch.float)
    subsets = {
        s: torch.tensor([i for i, x in enumerate(partitions) if x == s])
        for s in ("train", "validation", "test")
    }
    print("Partitions", Counter(partitions), flush=True)
    name = "model.embed_tokens.weight"
    shard = (
        args.checkpoint
        / json.loads((args.checkpoint / "model.safetensors.index.json").read_text())[
            "weight_map"
        ][name]
    )
    with safe_open(shard, framework="pt") as f:
        embeddings = f.get_tensor(name).float()
    tokenizer = Tokenizer.from_file(str(args.checkpoint / "tokenizer.json"))
    vectors, words, vocab = features([t for _, _, t in records], tokenizer, embeddings)
    del embeddings
    print("Vocabulary", len(vocab), flush=True)
    # Max pooling trains a passage classifier even when a long narration has only one cue.
    # Pool projected token scores, avoiding any model-generated quotes or identifiers.
    model = torch.nn.Linear(vectors.size(1), len(RULES))
    # Initialize with the matching embedding rather than a random max-pooling winner.
    prototypes = [
        "fajr",
        "zuhr",
        "asr",
        "maghrib",
        "isha",
        "friday",
        "prayer",
        "recite",
        "qibla",
        "mercy",
    ]
    word_ids = {w: i for i, w in enumerate(vocab)}
    with torch.no_grad():
        model.weight.copy_(vectors[[word_ids[w] for w in prototypes]] * 6)
        model.bias.fill_(-2)
    optimizer = torch.optim.AdamW(model.parameters(), lr=0.025)
    weights = (
        len(subsets["train"]) / labels[subsets["train"]].sum(0).clamp_min(1)
    ).sqrt()
    loss_fn = torch.nn.BCEWithLogitsLoss(pos_weight=weights)

    def pool(indices, scores):
        batch = [words[i] for i in indices.tolist()]
        lengths = torch.tensor([len(w) for w in batch])
        ids = torch.tensor([w for row in batch for w in row])
        return torch.segment_reduce(scores[ids], "max", lengths=lengths)

    best = -1
    for epoch in range(8):
        model.train()
        train = subsets["train"]
        for batch in train[torch.randperm(len(train))].split(768):
            # Only project tokens in this batch.
            unique = sorted({w for i in batch.tolist() for w in words[i]})
            token_scores = model(vectors[unique])
            scores = token_scores.new_zeros(len(vocab), len(RULES)).index_copy(
                0, torch.tensor(unique), token_scores
            )
            loss = loss_fn(pool(batch, scores), labels[batch])
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
        with torch.no_grad():
            val = subsets["validation"]
            metrics = evaluate(
                pool(val, model(vectors)), labels[val], torch.arange(len(val))
            )
            score = sum(x["average_precision"] for x in metrics.values()) / len(metrics)
            print(epoch + 1, "validation macro AP", round(score, 4), flush=True)
            if score > best:
                best = score
                best_epoch = epoch + 1
                torch.save(model.state_dict(), args.out / "head.pt")
    model.load_state_dict(torch.load(args.out / "head.pt", weights_only=True))
    with torch.no_grad():
        scores = model(vectors)
        results = torch.cat(
            [pool(i, scores) for i in torch.arange(len(words)).split(1024)]
        )
    report = {
        "source_counts": dict(Counter(x[1] for x in records)),
        "partitions": dict(Counter(partitions)),
        "source_hashes": hashes,
        "embedding_shard_sha256": digest(shard),
        "best_epoch": best_epoch,
        "validation_macro_ap": best,
        "weak_label_test": evaluate(results, labels, subsets["test"]),
    }
    checks = []
    rng = random.Random(42)
    for intent, *choices in CASES + SECOND_PASS + FINAL:
        truth = choices[0]
        rng.shuffle(choices)
        k = list(RULES).index(intent)
        values = [round(float(results[refs[r], k]), 5) for r in choices]
        guess = choices[values.index(max(values))]
        adjusted = [
            context_scores(records[refs[r]][2], results[refs[r]].tolist())[k]
            for r in choices
        ]
        allowed = [i for i, v in enumerate(adjusted) if v is not None]
        final = choices[max(allowed, key=lambda i: adjusted[i])] if allowed else None
        if values.count(max(values)) > 1:
            guess = None
        if allowed and adjusted.count(max(adjusted[i] for i in allowed)) > 1:
            final = None
        checks.append(
            {
                "intent": intent,
                "choices": choices,
                "logits": values,
                "preferred": truth,
                "prediction": guess,
                "filtered": final,
            }
        )
    report["contrast_checks"] = checks
    for key, subset in [
        ("development", checks[: -len(FINAL)]),
        ("unseen_collection", checks[-len(FINAL) :]),
    ]:
        report[key] = {
            field: sum(x["preferred"] == x[field] for x in subset)
            for field in ("prediction", "filtered")
        }
        report[key]["total"] = len(subset)
        print(key, report[key], flush=True)
    (args.out / "evaluation.json").write_text(json.dumps(report, indent=2) + "\n")
    # Portable inference table for this exact finite corpus, no passage text in the artifact.
    with (args.out / "scores.jsonl").open("w") as out:
        for (ref, _, text), row in zip(records, results.tolist()):
            print(
                json.dumps(
                    [
                        ref,
                        hashlib.sha256(text.encode()).hexdigest(),
                        [round(v, 5) for v in row],
                        context_scores(text, row),
                    ]
                ),
                file=out,
            )
    (args.out / "intents.json").write_text(json.dumps(list(RULES)) + "\n")


if __name__ == "__main__":
    main()
