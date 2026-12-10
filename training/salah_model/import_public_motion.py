"""Import raw 50 Hz UCI HAPT movements as isolated NOT_PRAYING research data.

Never turns daily-life postures into prayer labels, joins overlapping HAR
windows, invents gyro channels, or changes the app's deployed model.
"""

import argparse
from collections import Counter, defaultdict
import hashlib
import io
import json
import math
from pathlib import Path
import random
import tempfile
import zipfile


DATASET_ID = "uci_hapt_341"
SOURCE_URL = "https://archive.ics.uci.edu/dataset/341/smartphone+based+recognition+of+human+activities+and+postural+transitions"
SOURCE_DOI = "https://doi.org/10.24432/C54G7M"
ARCHIVE_URL = "https://archive.ics.uci.edu/static/public/341/smartphone+based+recognition+of+human+activities+and+postural+transitions.zip"
ARCHIVE_SHA256 = "4ac4ae064227c07045a99551876b54d204837e995e298b6488559e209b3deb09"
GRAVITY = 9.80665
SAMPLE_RATE_HZ = 50
WINDOW_SIZE = 5
MIN_SEQUENCE_WINDOWS = 20
ACTIVITIES = {
    1: "WALKING", 2: "WALKING_UPSTAIRS", 3: "WALKING_DOWNSTAIRS",
    4: "SITTING", 5: "STANDING", 6: "LAYING", 7: "STAND_TO_SIT",
    8: "SIT_TO_STAND", 9: "SIT_TO_LIE", 10: "LIE_TO_SIT",
    11: "STAND_TO_LIE", 12: "LIE_TO_STAND",
}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def participant_splits(subjects: list[int], seed: int = 42) -> dict[int, str]:
    """Every recording and activity from one participant stays in one partition."""
    subjects = sorted(set(subjects))
    if len(subjects) < 3:
        raise ValueError("Need at least three participants for independent train/validation/test data")
    random.Random(seed).shuffle(subjects)
    held_out = max(1, round(len(subjects) * 0.15))
    return {subject: ("test" if index < held_out else "val" if index < 2 * held_out else "train")
            for index, subject in enumerate(subjects)}


def read_member(archive: zipfile.ZipFile, name: str) -> str:
    info = archive.getinfo(name)
    if info.file_size > 32 * 1024 * 1024:
        raise ValueError(f"Unexpectedly large raw-data member: {name}")
    return archive.read(info).decode("utf-8", errors="replace")


def read_axes(archive: zipfile.ZipFile, name: str, scale: float) -> list[list[float]]:
    rows = []
    for line_number, line in enumerate(read_member(archive, name).splitlines(), 1):
        values = [float(value) * scale for value in line.split()]
        if len(values) != 3 or not all(math.isfinite(value) for value in values):
            raise ValueError(f"Invalid sensor row: {name}:{line_number}")
        rows.append(values)
    return rows


def read_segments(archive: zipfile.ZipFile) -> list[tuple[int, int, int, int, int]]:
    segments = []
    previous_end = {}
    for line in read_member(archive, "RawData/labels.txt").splitlines():
        fields = tuple(int(value) for value in line.split())
        if len(fields) != 5:
            raise ValueError("RawData/labels.txt must contain five columns")
        experiment, subject, activity, start, end = fields
        if (experiment <= 0 or subject <= 0 or activity not in ACTIVITIES or start < 1 or end < start):
            raise ValueError(f"Invalid annotated segment: {fields}")
        key = (experiment, subject)
        if start <= previous_end.get(key, 0):
            raise ValueError(f"Overlapping or unordered annotated segments: {fields}")
        previous_end[key] = end
        segments.append(fields)
    if not segments:
        raise ValueError("No annotated raw sensor segments")
    return segments


def make_window(accel: list[list[float]], gyro: list[list[float]], *, subject: int,
                experiment: int, activity: int, segment_start: int, sample_start: int,
                split: str) -> dict:
    if len(accel) != WINDOW_SIZE or len(gyro) != WINDOW_SIZE:
        raise ValueError("A model window requires five real samples from each sensor")
    means = [sum(row[axis] for row in accel) / WINDOW_SIZE for axis in range(3)]
    gyro_means = [sum(row[axis] for row in gyro) / WINDOW_SIZE for axis in range(3)]
    participant = f"{DATASET_ID}:user{subject:02d}"
    # Deliberately NOT an epoch/collection date: raw HAPT supplies sample offsets.
    timestamp = sample_start * 1000 // SAMPLE_RATE_HZ
    return {
        "schema_version": 2, "collection_mode": "public_dataset",
        "label_source": "dataset_annotation", "dataset_id": DATASET_ID,
        "license_status": "conflicting_terms_research_only", "deployment_allowed": False,
        "participant_id": participant, "dataset_split": split,
        "session_id": f"{participant}:exp{experiment:02d}:segment{segment_start}:activity{activity}",
        "posture": "NOT_PRAYING", "original_activity": ACTIVITIES[activity],
        "sensor_placement": "waist", "sample_rate_hz": SAMPLE_RATE_HZ,
        "acceleration_unit": "m/s^2", "gyroscope_unit": "rad/s",
        "timestamp": timestamp, "timestamp_origin": "recording_relative_ms",
        "accel_x": [row[0] for row in accel], "accel_y": [row[1] for row in accel],
        "accel_z": [row[2] for row in accel], "gyro_x": [row[0] for row in gyro],
        "gyro_y": [row[1] for row in gyro], "gyro_z": [row[2] for row in gyro],
        "pitch": math.degrees(math.atan2(means[1], means[2])),
        "roll": math.degrees(math.atan2(means[0], means[2])),
        "accel_magnitude": math.sqrt(sum(value * value for value in means)),
        "gyro_magnitude": math.sqrt(sum(value * value for value in gyro_means)),
    }


def import_hapt(archive_path: Path, output: Path, *, research_only: bool = False,
                max_windows_per_activity: int = 200, expected_sha256: str = ARCHIVE_SHA256) -> dict:
    if not research_only:
        raise ValueError("HAPT has conflicting license terms. Explicit research_only consent is required; deployment remains blocked.")
    if max_windows_per_activity < MIN_SEQUENCE_WINDOWS:
        raise ValueError("Each activity budget must allow at least one complete 20-window sequence")
    if output.exists():
        raise FileExistsError(f"Refusing to overwrite existing data: {output}")
    digest = sha256_file(archive_path)
    if digest != expected_sha256:
        raise ValueError("Archive SHA-256 mismatch; inspect the upstream version before importing")
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive_path) as archive, tempfile.TemporaryDirectory(prefix=".hapt-", dir=output.parent) as temporary:
        staging = Path(temporary) / "dataset"
        staging.mkdir()
        readme = read_member(archive, "README.txt")
        if "Any commercial use is prohibited" not in readme:
            raise ValueError("The source terms changed; re-review the license before importing")
        labels = {int(parts[0]): parts[1] for line in read_member(archive, "activity_labels.txt").splitlines()
                  if (parts := line.split())}
        if labels != ACTIVITIES:
            raise ValueError("Unexpected source activity labels")
        segments = read_segments(archive)
        splits = participant_splits([segment[1] for segment in segments])
        budgets = Counter()
        subjects = defaultdict(Counter)
        activities = Counter()
        current_recording = None
        accel = gyro = None
        dropped_short = 0
        for experiment, subject, activity, start, end in segments:
            recording = (experiment, subject)
            if recording != current_recording:
                accel = read_axes(archive, f"RawData/acc_exp{experiment:02d}_user{subject:02d}.txt", GRAVITY)
                gyro = read_axes(archive, f"RawData/gyro_exp{experiment:02d}_user{subject:02d}.txt", 1.0)
                if len(accel) != len(gyro):
                    raise ValueError(f"Unaligned acceleration and gyroscope lengths: {recording}")
                current_recording = recording
            if end > len(accel):
                raise ValueError(f"Annotation exceeds real sensor samples: {recording}")
            budget = max_windows_per_activity - budgets[(subject, activity)]
            windows = min((end - start + 1) // WINDOW_SIZE, budget)
            if windows < MIN_SEQUENCE_WINDOWS:
                dropped_short += 1
                continue
            filename = f"public_{DATASET_ID}_user{subject:02d}.jsonl"
            with (staging / filename).open("a", encoding="utf-8") as stream:
                for index in range(windows):
                    # The archive's labels are one-based and inclusive; Python slices are not.
                    offset = start - 1 + index * WINDOW_SIZE
                    row = make_window(accel[offset:offset + WINDOW_SIZE], gyro[offset:offset + WINDOW_SIZE],
                        subject=subject, experiment=experiment, activity=activity, segment_start=start,
                        sample_start=offset, split=splits[subject])
                    stream.write(json.dumps(row, separators=(",", ":"), allow_nan=False) + "\n")
            budgets[(subject, activity)] += windows
            subjects[subject][ACTIVITIES[activity]] += windows
            activities[ACTIVITIES[activity]] += windows
        generated = sorted(staging.glob("*.jsonl"))
        if not generated:
            raise ValueError("No complete sensor sequences were imported")
        manifest = {
            "dataset_id": DATASET_ID, "source_url": SOURCE_URL, "doi": SOURCE_DOI,
            "archive_url": ARCHIVE_URL, "archive_sha256": digest,
            "attribution": "Reyes-Ortiz, Anguita, Oneto, Parra (2015), Smartphone-Based Recognition of Human Activities and Postural Transitions",
            "license_status": "conflicting_terms_research_only", "deployment_allowed": False,
            "license_conflict": "UCI currently lists CC BY 4.0; bundled README prohibits any commercial use. No deployment permission inferred.",
            "purpose": "Background/non-prayer research only; not Salah training labels or proof of pocket accuracy",
            "sensor_placement": "waist", "sample_rate_hz": SAMPLE_RATE_HZ,
            "conversion": "Original raw acceleration g -> m/s^2; gyro rad/s unchanged; non-overlapping 100ms windows; no synthetic upsampling",
            "split_strategy": "participant_isolated", "split_seed": 42,
            "participants": {f"{DATASET_ID}:user{subject:02d}": split for subject, split in sorted(splits.items())},
            "max_windows_per_activity_per_participant": max_windows_per_activity,
            "windows_per_original_activity": dict(sorted(activities.items())),
            "total_windows": sum(activities.values()), "skipped_short_or_budget_exhausted_segments": dropped_short,
            "files": {file.name: {"sha256": sha256_file(file), "bytes": file.stat().st_size} for file in generated},
        }
        (staging / "SOURCE_README.txt").write_text(readme, encoding="utf-8")
        (staging / "public_dataset_manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        staging.rename(output)
        return manifest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, required=True, help="Unmodified UCI HAPT 341 ZIP")
    parser.add_argument("--output", type=Path, required=True, help="NEW isolated output directory, never the app assets or train_ready")
    parser.add_argument("--research-only", action="store_true", help="Acknowledge conflicting/noncommercial terms; cannot enable deployment")
    parser.add_argument("--max-windows-per-activity", type=int, default=200)
    args = parser.parse_args()
    manifest = import_hapt(args.archive, args.output, research_only=args.research_only,
        max_windows_per_activity=args.max_windows_per_activity)
    print(json.dumps({key: manifest[key] for key in ("dataset_id", "total_windows", "license_status", "deployment_allowed")}, indent=2))


if __name__ == "__main__":
    main()
