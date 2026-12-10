"""Validated opt-in public negatives with preassigned participant-isolated splits."""

import json
from pathlib import Path

from feature_engineering import create_sequences, validate_training_sample
from import_public_motion import sha256_file
from import_wisdm_motion import ARCHIVE_SHA256, DATASET_ID
import numpy as np


def load_public_background(directory: Path, *, training: bool = True,
                           expected_archive_sha256: str = ARCHIVE_SHA256) -> tuple[dict, dict]:
    manifest = json.loads((directory / "public_dataset_manifest.json").read_text())
    if (manifest.get("dataset_id") != DATASET_ID or manifest.get("license_status") != "CC-BY-4.0" or
            manifest.get("archive_sha256") != expected_archive_sha256 or manifest.get("split_strategy") != "participant_isolated"):
        raise ValueError("Only the reviewed, attributable WISDM source with participant-isolated splits is enabled")
    participants = manifest.get("participants", {})
    result = {split: [] for split in ("train", "val", "test")}
    seen_participants = {}
    loaded = 0
    for name, info in manifest.get("files", {}).items():
        if Path(name).name != name or not name.startswith(f"public_{DATASET_ID}_") or not name.endswith(".jsonl"):
            raise ValueError("Unsafe or unrelated public-data file name")
        file = directory / name
        if file.stat().st_size != info["bytes"] or sha256_file(file) != info["sha256"]:
            raise ValueError(f"Public-data checksum mismatch: {name}")
        with file.open() as stream:
            for line in stream:
                row = json.loads(line)
                error = validate_training_sample(row)
                if error:
                    raise ValueError(f"Invalid public sensor window in {name}: {error}")
                participant = row.get("participant_id")
                expected = participants.get(participant, {}).get("split")
                split = row.get("dataset_split")
                if (expected not in result or split != expected or row.get("dataset_id") != DATASET_ID or
                        row.get("posture") != "NOT_PRAYING" or row.get("collection_mode") != "public_dataset" or
                        row.get("label_source") != "dataset_annotation" or row.get("license_status") != "CC-BY-4.0" or
                        row.get("sensor_placement") != "pocket" or row.get("sample_rate_hz") != 50 or
                        row.get("acceleration_unit") != "m/s^2" or row.get("gyroscope_unit") != "rad/s"):
                    raise ValueError(f"Public provenance, label or participant partition mismatch in {name}")
                if participant in seen_participants and seen_participants[participant] != split:
                    raise ValueError("A public participant leaks across partitions")
                seen_participants[participant] = split
                loaded += 1
                # Ordinary sitting/standing and hand-only activities can be physically
                # identical to static prayer poses at the phone. Keep their labelled
                # streams for session-level false-positive evaluation, not pose labels.
                if training and (row.get("pose_training_eligible") is not True or
                                 row.get("original_activity") not in {"walking", "jogging", "stairs", "kicking"}):
                    continue
                row["_source_file"] = name
                result[split].append(row)
    if loaded != manifest.get("total_windows"):
        raise ValueError("Public manifest count does not match the actual windows")
    if any(not rows for rows in result.values()):
        raise ValueError("Every public participant partition must contain usable data")
    summary = {key: manifest[key] for key in ("dataset_id", "source_url", "doi", "archive_sha256",
        "attribution", "license_status", "sensor_placement", "split_strategy", "resampling")}
    summary["windows_used"] = {split: len(rows) for split, rows in result.items()}
    summary["purpose"] = "dynamic_background_training" if training else "full_session_background_evaluation"
    return result, summary


def append_public_background(local_splits: dict, directory: Path, *, sequence_length: int = 20,
                             stride: int = 3, expected_archive_sha256: str = ARCHIVE_SHA256) -> tuple[dict, list, dict]:
    """Append after local session splitting; never reshuffle public participants."""
    partitions, summary = load_public_background(directory, expected_archive_sha256=expected_archive_sha256)
    merged = {}
    samples = []
    for split, rows in partitions.items():
        x, y = create_sequences(rows, sequence_length=sequence_length, stride=stride)
        if not len(x):
            raise ValueError(f"No complete public sequences in {split}")
        local_x, local_y = local_splits[split]
        merged[split] = (np.concatenate((local_x, x)), np.concatenate((local_y, y)))
        samples.extend(rows)
    return merged, samples, summary
