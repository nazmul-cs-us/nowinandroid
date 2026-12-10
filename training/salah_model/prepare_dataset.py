"""Consolidate salah recordings into one training-ready directory.

The raw `data/` tree mixes three things: genuine hand-labelled recordings, the
same files copied into several folders, and live recordings whose labels came
from the model itself. Training on that last group teaches the model its own
mistakes, so this script decides file by file and writes a clean copy into
`data/train_ready/` instead of editing anything in place.

Usage:
    python prepare_dataset.py                 # writes data/train_ready/
    python prepare_dataset.py --dry-run       # report decisions only
"""

import argparse
import hashlib
import json
import shutil
from collections import Counter
from pathlib import Path

DATA_ROOT = Path(__file__).parent / "data"
OUTPUT_DIR = DATA_ROOT / "train_ready"

# Live recordings are labelled by the model under evaluation. They only become
# ground truth after the in-app Review & Label pass rewrites them as
# salah_reviewed_*. Anything still carrying live-origin labels stays out.
#
# Keyed by session id, not filename. Recordings get renamed — SalahRecordingName.kt
# inserts a contents descriptor, turning salah_data_20260721_174405_e035130b.jsonl into
# salah_data_partial6_20260721_174405_e035130b.jsonl — and a filename key silently stops
# matching, letting poisoned data back into training. The session id is written into every
# row and never changes.
QUARANTINE_SESSIONS = {
    "1d6b7f63":
        "live labels, never reviewed in-app (the file the shipped model was trained on)",
    "e035130b":
        "live labels under a manual filename: 51 posture segments, several under 0.5s",
}

# Manual recordings predate schema v2 and so have no collection_mode field. Each
# holds exactly one posture chosen by hand before recording started, which is
# what manual mode means, so the provenance is reconstructed rather than invented.
LEGACY_MANUAL_DIR = "archive_march_2026"

# The recorder emits one window per 100ms. A window is only kept if it sits at least this
# far after the previous kept one: below the 100ms nominal period so ordinary jitter (the
# observed median is 101ms) is never thinned, and far enough above the 51ms of the
# over-sampled session that its extra windows are dropped. See decimate_to_window_period.
TARGET_WINDOW_PERIOD_MS = 100
MIN_WINDOW_GAP_MS = 90


MODE_PREFIXES = ("salah_reviewed_", "salah_guided_", "salah_live_", "salah_data_")

POSTURE_SLUGS = {
    "QIYAM": "qiyam",
    "RUKU": "ruku",
    "GOING_TO_SUJUD": "going2sujud",
    "SUJUD": "sujud",
    "JALSA": "jalsa",
    "TASHAHHUD": "tashahhud",
    "QIYAM_RISING": "qiyamrising",
    "RISING_TO_QIYAM": "rising2qiyam",
    "NOT_PRAYING": "notpraying",
}


def looks_like_manual(rows: list[dict]) -> bool:
    """A manual recording is one posture, one session, held continuously."""
    return (
        len({r.get("posture") for r in rows}) == 1
        and len({r.get("session_id") for r in rows}) == 1
    )


def descriptive_name(name: str, rows: list[dict]) -> str:
    """Filename that states what the recording holds.

    Mirrors SalahRecordingName.kt on the app side so a file keeps one name whether it
    was written by the phone or consolidated here. The descriptor goes after the mode
    prefix, which keeps the `startswith` provenance gates in feature_engineering.py
    working untouched.
    """
    prefix = next((p for p in MODE_PREFIXES if name.startswith(p)), None)
    if prefix is None:
        return name
    rest = name[len(prefix):]
    # A descriptor, when present, sits before the 8-digit date stamp.
    tail = rest if rest[:8].isdigit() else rest.split("_", 1)[1]

    # Live labels come from the model, so describing them would dress a guess up as truth.
    if prefix == "salah_live_":
        return prefix + tail

    postures = {r.get("posture") for r in rows} - {None}
    if not rows:
        descriptor = "empty"
    elif len(postures) == 1:
        descriptor = POSTURE_SLUGS.get(next(iter(postures)), "unknown")
    elif prefix == "salah_reviewed_" and rows[0].get("target_rakah_count") is not None:
        descriptor = f"{rows[0]['target_rakah_count']}rakah"
    elif len(postures) == len(POSTURE_SLUGS):
        descriptor = "full"
    else:
        descriptor = f"partial{len(postures)}"
    return f"{prefix}{descriptor}_{tail}"


def decimate_to_window_period(rows: list[dict]) -> tuple[list[dict], int]:
    """Thin a recording down to one window per [TARGET_WINDOW_PERIOD_MS].

    `SalahDataCollectionService` builds a window from a fixed *count* of samples, so when
    the framework delivered sensor events faster than the requested 50Hz the window period
    halved: one session was recorded at ~51ms per window while every other is at ~101ms.
    A sequence of 20 windows then spans 1s in that session and 2s everywhere else, which
    is the same posture at two different time scales — exactly what a temporal model must
    not see. The recorder now pins the rate, but recordings made before that fix still
    need thinning here.

    Windows are kept greedily by timestamp, so the pauses a guided session leaves between
    postures are preserved rather than counted as spacing. Recordings already at the
    target period keep every window.

    Returns the kept rows and how many were dropped.
    """
    ordered = sorted(rows, key=lambda r: r.get("timestamp", 0))
    kept: list[dict] = []
    last_ts: float | None = None
    for row in ordered:
        ts = row.get("timestamp")
        if ts is None:
            kept.append(row)
            continue
        if last_ts is None or (ts - last_ts) >= MIN_WINDOW_GAP_MS:
            kept.append(row)
            last_ts = ts
    return kept, len(ordered) - len(kept)


_output_dir_cleaned = False


def ensure_clean_output_dir(output_dir: Path = OUTPUT_DIR) -> None:
    """Empty train_ready once per run, before the first file is written.

    Recordings get renamed as their contents are re-derived (a session can go
    from `..._full_...` to `..._partial8_...`), so copying without clearing left
    the previous name behind. Two files, one session id — the session then lands
    in more than one split and the test score reads high for the wrong reason.
    """
    global _output_dir_cleaned
    output_dir.mkdir(parents=True, exist_ok=True)
    if not _output_dir_cleaned:
        for stale in output_dir.glob("*.jsonl"):
            stale.unlink()
        _output_dir_cleaned = True


def labeled_prayer_structure(postures) -> tuple[int, bool, bool]:
    """Same core cycle contract as Android LabeledPrayerStructure; not sensor inference."""
    stage, cycles, previous, bad_order, final_sitting = 0, 0, None, False, False
    standing = {"QIYAM", "QIYAM_RISING", "RISING_TO_QIYAM"}
    seated = {"JALSA", "TASHAHHUD"}
    for posture in postures:
        if posture == "GOING_TO_SUJUD":
            continue
        pose = "standing" if posture in standing else "seated" if posture in seated else {
            "RUKU": "ruku", "SUJUD": "sujud", "NOT_PRAYING": "background"}.get(posture, "invalid")
        if pose == previous:
            continue
        previous = pose
        if pose == "standing":
            if stage in {0, 1, 6}:
                stage = 1
            elif stage in {2, 3}:
                stage = 3
            else:
                bad_order, stage = True, 1
        elif pose == "ruku":
            if stage == 1:
                stage, final_sitting = 2, False
            else:
                bad_order = True
        elif pose == "sujud":
            if stage == 3:
                stage = 4
            elif stage == 5:
                cycles, stage, final_sitting = cycles + 1, 6, False
            else:
                bad_order = True
        elif pose == "seated":
            if stage == 4:
                stage = 5
            elif stage == 6:
                final_sitting = True
            else:
                bad_order = True
        elif pose == "background":
            if stage not in {0, 1, 6}:
                bad_order = True
            stage = 0
        else:
            bad_order = True
    return cycles, bad_order or stage in {2, 3, 4, 5}, final_sitting


def recording_quality_issues(rows: list[dict]) -> list[str]:
    """Flag implausible reviewed prayer labels without modifying raw ground truth."""
    if not rows:
        return ["empty file"]
    if any(row.get("review_status") == "draft" for row in rows):
        return ["draft labels are not confirmed for training"]
    if any(row.get("collection_mode") == "public_dataset" for row in rows):
        return ["public motion data must use its own verified participant-split loader"]
    targets = {row.get("target_rakah_count") for row in rows} & {2, 3, 4}
    reviewed_prayer = all(row.get("collection_mode") == "live" and row.get("human_reviewed") is True for row in rows)
    if reviewed_prayer and targets:
        if len(targets) != 1:
            return ["conflicting target rak'ah counts"]
        count, invalid_order, final_sitting = labeled_prayer_structure(row.get("posture") for row in rows)
        if "SUJUD" not in {row.get("posture") for row in rows}:
            return ["reviewed prayer with a target rak'ah count contains no SUJUD labels; re-review the original recording"]
        if count != next(iter(targets)) or invalid_order or not final_sitting:
            return [f"reviewed prayer labels do not form the target complete prayer ({count} ordered two-prostration cycles); re-review the source"]
    return []


def main(dry_run: bool, output_dir: Path = OUTPUT_DIR, require_context: bool = False) -> None:
    output_dir = output_dir.resolve()
    if not dry_run and output_dir != OUTPUT_DIR.resolve() and output_dir.exists():
        raise FileExistsError(f"Refusing to overwrite an existing experiment dataset: {output_dir}")
    excluded_roots = {OUTPUT_DIR.resolve(), output_dir, (DATA_ROOT / "public").resolve()}
    sources = sorted(p for p in DATA_ROOT.rglob("*.jsonl") if not (set(p.resolve().parents) & excluded_roots))

    seen: dict[str, Path] = {}
    kept: list[tuple[Path, str, int, str]] = []
    skipped: list[tuple[Path, str]] = []

    for path in sources:
        digest = hashlib.md5(path.read_bytes()).hexdigest()
        if digest in seen:
            skipped.append((path, f"duplicate of {seen[digest].relative_to(DATA_ROOT)}"))
            continue
        seen[digest] = path

        rows = [json.loads(line) for line in path.read_text().splitlines() if line.strip()]
        if not rows:
            skipped.append((path, "empty file"))
            continue
        if require_context:
            people = {row.get("participant_id") for row in rows}
            pockets = {row.get("pocket_placement") for row in rows}
            if len(people) != 1 or not next(iter(people)) or len(pockets) != 1 or not pockets <= {"front_trouser", "shirt_chest"}:
                skipped.append((path, "context-complete cohort requires one real participant code and known pocket per recording; nothing was guessed"))
                continue
        quality = recording_quality_issues(rows)
        if quality:
            skipped.append((path, "; ".join(quality)))
            continue

        # Checked against the ids actually present in the file, so a renamed copy of a
        # quarantined recording is still caught.
        quarantined = {
            row.get("session_id") for row in rows
        } & QUARANTINE_SESSIONS.keys()
        if quarantined:
            session = sorted(quarantined)[0]
            skipped.append((path, f"{QUARANTINE_SESSIONS[session]} [session {session}]"))
            continue

        if rows[0].get("collection_mode") is not None:
            note = f"schema v{rows[0].get('schema_version')} {rows[0]['collection_mode']}"
        elif path.parent.name == LEGACY_MANUAL_DIR and looks_like_manual(rows):
            for row in rows:
                row["schema_version"] = 2
                row["collection_mode"] = "manual"
                row["label_source"] = "manual_selection"
            note = f"legacy manual, provenance reconstructed ({rows[0]['posture']})"
        else:
            skipped.append((path, "no collection_mode and not a single-posture manual take"))
            continue

        rows, dropped = decimate_to_window_period(rows)
        if dropped:
            note += f", thinned to {TARGET_WINDOW_PERIOD_MS}ms windows (-{dropped})"

        out_name = descriptive_name(path.name, rows)
        kept.append((path, out_name, len(rows), note))
        if not dry_run:
            ensure_clean_output_dir(output_dir)
            # Copying only stays correct while the rows are untouched; a rewritten
            # provenance or a thinned recording has to be written out.
            if rows[0].get("label_source") == "manual_selection" or dropped:
                (output_dir / out_name).write_text(
                    "".join(json.dumps(r) + "\n" for r in rows)
                )
            else:
                shutil.copy2(path, output_dir / out_name)

    print(f"{'Would keep' if dry_run else 'Kept'} {len(kept)} files:")
    for _, out_name, count, note in kept:
        print(f"  {out_name:56s} {count:5d} rows  [{note}]")
    print(f"\nExcluded {len(skipped)} files:")
    for path, reason in skipped:
        print(f"  {path.relative_to(DATA_ROOT)}\n      -> {reason}")

    sessions_per_class: dict[str, set] = {}
    for path, _, _, _ in kept:
        for line in path.read_text().splitlines():
            if not line.strip():
                continue
            row = json.loads(line)
            sessions_per_class.setdefault(row["posture"], set()).add(row["session_id"])

    print("\nIndependent sessions per class (train/val/test split needs 3):")
    all_session_counts = [
        (posture, sessions_per_class.get(posture, set()))
        for posture in POSTURE_SLUGS
    ]
    for posture, ids in sorted(all_session_counts, key=lambda kv: len(kv[1])):
        mark = "ok " if len(ids) >= 3 else "SHORT"
        print(f"  {mark} {posture:16s} {len(ids)}")

    if not dry_run:
        print(f"\nWrote {output_dir}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dry-run", action="store_true", help="report decisions only")
    parser.add_argument("--output-dir", type=Path, default=OUTPUT_DIR,
                        help="Use a NEW experiment directory to preserve the existing train_ready dataset")
    parser.add_argument("--require-recording-context", action="store_true", help="Curate only records with a participant code and known pocket; preserve unknown legacy files separately")
    args = parser.parse_args()
    main(args.dry_run, args.output_dir, require_context=args.require_recording_context)
