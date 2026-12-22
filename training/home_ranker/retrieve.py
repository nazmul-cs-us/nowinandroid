"""Offline full-corpus retrieval and ranking experiment for the five Home tiles."""

import json
import re
import sqlite3

import torch
import torch.nn.functional as F
from semantic import INDEX, MODEL, REV, ROOT, Encoder, corpus
from train import (
    CASES,
    FINAL,
    FRIDAY,
    PATTERNS,
    RULES,
    SECOND_PASS,
    digest,
    normalize,
    split,
    targets,
)

PRAYERS = list(RULES)[:6]
QUESTIONS = {
    "fajr": "The two rakahs before Fajr prayer and offering the dawn prayer on time",
    "dhuhr": "Offering the Zuhr prayer at noon after the sun declines",
    "asr": "The importance of observing the afternoon Asr prayer on time",
    "maghrib": "Performing the Maghrib prayer when the sun sets",
    "isha": "Performing the Isha prayer at night before sleep",
    "friday": "Preparing for congregational Jumuah prayers on Friday",
    "salah": "How to bow and prostrate calmly in salah and perform the prayer",
    "reading": "Learning and reciting the Quran carefully and teaching it to others",
    "qibla": "The direction of prayer. Turn your face toward the Kaaba at the Sacred Mosque in Makkah.",
    "guidance": "Finding comfort through remembrance of Allah and seeking His forgiveness and mercy",
}
GUIDANCE = {
    "morning": "Morning supplication after waking up, giving thanks to Allah",
    "midday": "Remember Allah and be grateful during the day",
    "evening": "Evening supplications for protection and remembrance",
    "bedtime": "A supplication before going to sleep at night",
}
DIRECTION = re.compile(
    r"\b(?:qibla\w*|ka['’`]?ba\w*|sacred mosque|masjid al.haram)\b", re.IGNORECASE
)
CHANGE = re.compile(
    r"\b(?:turn(?:ed|ing)? (?:your |thy |their |the )?(?:face\w* |direction )?(?:to|toward\w*)|change\w* (?:of |to )?(?:the )?qibla\w*|(?:ordered|commanded|directed) to (?:pray )?fac(?:e|ing) (?:the )?ka['’`]?ba\w*|direction of (?:the )?prayer|qibla\w* (?:was|has been) changed)",
    re.IGNORECASE,
)
# Exclude explicit negative grades. Missing grade metadata is not proof of authenticity.
WEAK_GRADE = re.compile(
    r"\b(?:da[‘’'`-]?(?:i{1,2}|ee)f|mawdu|fabricated)\b|[([]weak[)\]]", re.IGNORECASE
)
TRAVEL = re.compile(
    r"\b(?:travel\w*|journey\w*|hajj|pilgrimage|muzdalifa\w*|umrah)\b", re.IGNORECASE
)
AVOID = re.compile(
    r"\b(?:funeral|janazah|burial|eclipse|rain|mantle|cloak|reliev\w* himself|urinate|defecate|frontier post)\b",
    re.IGNORECASE,
)
TIME_CUES = {
    k: re.compile(p, re.IGNORECASE)
    for k, p in {
        "morning": r"\b(?:morning|awaking|waking up|awakened)\b",
        "evening": r"\b(?:evening|sunset)\b",
        "bedtime": r"\b(?:sleep|bedtime|going to bed)\b",
    }.items()
}


def fit(vectors, owners, data):
    by_id = {r: t for r, _, t in data}
    held = {
        normalize(by_id[r]) for _, *refs in CASES + SECOND_PASS + FINAL for r in refs
    }
    held.update(normalize(t) for _, c, t in data if c == "sunan_nasai")
    folds = [split(t, held) for _, _, t in data]
    train = torch.tensor([i for i, x in enumerate(folds) if x == "train"])
    val = torch.tensor([i for i, x in enumerate(folds) if x == "validation"])
    y = torch.tensor([targets(t) for _, _, t in data], dtype=torch.float32)
    mean = F.normalize(
        torch.zeros(len(data), vectors.size(1)).index_add_(0, owners, vectors)
    )
    torch.manual_seed(847)
    head = torch.nn.Linear(mean.size(1), len(RULES))
    opt = torch.optim.AdamW(head.parameters(), lr=0.025)
    weights = (len(train) / y[train].sum(0).clamp_min(1)).sqrt()
    loss_fn = torch.nn.BCEWithLogitsLoss(pos_weight=weights)
    best = float("inf")
    for epoch in range(12):
        for batch in train[torch.randperm(len(train))].split(512):
            loss = loss_fn(head(mean[batch]), y[batch])
            opt.zero_grad()
            loss.backward()
            opt.step()
        with torch.no_grad():
            vl = loss_fn(head(mean[val]), y[val]).item()
            if vl < best:
                best = vl
                ep = epoch + 1
                torch.save(head.state_dict(), INDEX / "semantic_head.pt")
    head.load_state_dict(torch.load(INDEX / "semantic_head.pt", weights_only=True))
    return head(mean).sigmoid().detach(), {
        "training": len(train),
        "validation": len(val),
        "epoch": ep,
        "weak_validation_loss": best,
    }


def options(tile, intent):
    if tile == "prayer":
        return "What is the time and importance of this prayer? " + QUESTIONS[intent]
    if tile == "salah":
        return "The Prophet's practice and Sunnah. " + QUESTIONS[intent]
    if tile == "guidance":
        return GUIDANCE[intent]
    return QUESTIONS[tile]


def routine_chapters():
    path = ROOT / "sources" / "fortress_of_the_muslim.db"
    db = sqlite3.connect(path.resolve().as_uri() + "?mode=ro", uri=True)
    try:
        return {
            f"fortress_of_the_muslim:{i}": title
            for i, title in db.execute(
                "SELECT i.id, c.title FROM invocations i JOIN chapters c ON c.id=i.chapter_id"
            )
        }
    finally:
        db.close()


def eligible(tile, intent, collection, text, chapter=None):
    if tile == "reading":
        return collection == "quran"
    if WEAK_GRADE.search(text) or AVOID.search(text):
        return False
    if tile in ("prayer", "salah"):
        if TRAVEL.search(text):
            return False
        if (
            collection in ("fortress_of_the_muslim", "quranic_duas", "quran")
            and tile == "salah"
        ):
            return False
        if intent != "friday" and PATTERNS[FRIDAY].search(text):
            return False
        if intent == "friday" and not re.search(
            r"\b(?:bath|wash|purif\w*|attend\w*|call|hasten|khutba\w*|sermon|prepare\w*|going)\b",
            text,
            re.IGNORECASE,
        ):
            return False
        return bool(PATTERNS[PRAYERS.index(intent)].search(text))
    if tile == "qibla":
        return bool(DIRECTION.search(text) and CHANGE.search(text))
    if intent == "bedtime":
        return chapter == "Before sleeping"
    if intent == "morning" and chapter == "When waking up":
        return True
    if intent in ("morning", "evening"):
        if chapter != "In the morning and evening":
            return False
        opposite = r"\bevening\b" if intent == "morning" else r"\b(?:morning|new day)\b"
        return not re.search(opposite, text, re.IGNORECASE)
    if chapter in (
        "When waking up",
        "Before sleeping",
        "In the morning and evening",
    ) or any(p.search(text) for p in TIME_CUES.values()):
        return False
    return bool(PATTERNS[-1].search(text))


def main():
    torch.set_num_threads(4)
    data, hashes = corpus()
    info = json.loads((INDEX / "index.json").read_text())
    if (
        info["revision"] != REV
        or info["sources"] != hashes
        or info["model"] != digest(MODEL / "model.safetensors")
        or info["sha256"] != digest(INDEX / "passages.pt")
    ):
        raise ValueError("Rebuild stale index")
    index = torch.load(INDEX / "passages.pt", weights_only=True)
    vectors = index["vectors"].float()
    owners = index["owners"]
    predictions, report = fit(vectors, owners, data)
    print(report, flush=True)
    tasks = (
        [(tile, p) for tile in ("prayer", "salah") for p in PRAYERS]
        + [("qibla", "qibla")]
        + [("guidance", p) for p in GUIDANCE]
    )
    queries, _ = Encoder().encode(
        [options(*task) for task in tasks]
        + list(QUESTIONS.values())
        + [
            "The change of Qiblah from praying towards Jerusalem (Bait al-Maqdis) to facing the Kaaba in Makkah."
        ]
    )
    scores = torch.full((len(data), len(queries)), -1.0).scatter_reduce_(
        0, owners[:, None].expand(-1, len(queries)), vectors @ queries.T, "amax"
    )
    # Preserve the original single-query diagnostic separately from the tile retrieval path.
    direction = tasks.index(("qibla", "qibla"))
    scores[:, direction] = torch.maximum(scores[:, direction], scores[:, -1])
    scores = scores.numpy()
    predictions = predictions.numpy()
    chapters = routine_chapters()
    ranks = {}
    for j, (tile, intent) in enumerate(tasks):
        k = list(RULES).index("guidance" if tile == "guidance" else intent)
        mixed = 0.8 * scores[:, j] + 0.2 * predictions[:, k]
        candidates = []
        seen = set()
        for i in (-mixed).argsort():
            ref, collection, text = data[i]
            # Routine queries can only return a chapter from the invocation database.
            if tile == "guidance" and intent != "midday" and ref not in chapters:
                continue
            if not eligible(tile, intent, collection, text, chapters.get(ref)):
                continue
            key = normalize(text)
            if key in seen:
                continue
            seen.add(key)
            candidates.append(
                [ref, round(float(scores[i, j]), 5), round(float(mixed[i]), 5)]
            )
        ranks[tile + "/" + intent] = candidates
        print(tile, intent, len(candidates), candidates[:1], flush=True)
    report["contrast"] = []
    ids = {r: i for i, (r, _, _) in enumerate(data)}
    for intent, *refs in FINAL:
        k = list(RULES).index(intent)
        sims = {r: float(scores[ids[r], len(tasks) + k]) for r in refs}
        combined = {
            r: 0.8 * s + 0.2 * float(predictions[ids[r], k]) for r, s in sims.items()
        }
        # These generic comparisons are distinct from the actual tile pipeline.
        # Only Qibla has the same query and intent as its Home tile.
        if intent == "qibla":
            selected = next(
                (
                    ref
                    for ref, cosine, _ in ranks["qibla/qibla"]
                    if ref in refs and cosine >= 0.45
                ),
                None,
            )
            report.setdefault("qibla_route", []).append(
                {"preferred": refs[0], "selected": selected}
            )
        report["contrast"].append(
            {
                "intent": intent,
                "preferred": refs[0],
                "dense": max(sims, key=sims.get),
                "combined": max(combined, key=combined.get),
            }
        )
    (INDEX / "rankings.json").write_text(json.dumps(ranks))
    (INDEX / "fit.json").write_text(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
