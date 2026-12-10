"""Convert WISDM PHONE IMU recordings to attributable, participant-isolated background data.

Uses both real sensor streams and their overlap, with bounded linear resampling
onto the app's 50 Hz grid. Never reads watch data or manufactures prayer labels.
"""

import argparse
from bisect import bisect_left
from collections import Counter, defaultdict
from contextlib import contextmanager
from dataclasses import dataclass
import io
import json
import math
from pathlib import Path
import shutil
import tempfile
import zipfile

from import_public_motion import participant_splits, sha256_file


DATASET_ID = "wisdm_507"
ARCHIVE_URL = "https://archive.ics.uci.edu/static/public/507/wisdm+smartphone+and+smartwatch+activity+and+biometrics+dataset.zip"
ARCHIVE_SHA256 = "6e0147f181d8f5275918db65eeb9dc842a0185d37cb6b2f30cbf74ee6e205469"
SOURCE_URL = "https://archive.ics.uci.edu/dataset/507/wisdm+smartphone+and+smartwatch+activity+and+biometrics+dataset"
SOURCE_DOI = "https://doi.org/10.24432/C5HK59"
DESCRIPTION_SHA256 = "1d378fb33f871714cf2b1fbec65bab7eeed93e1892fc1460d80e45c022ce92ba"
ROOT = "wisdm-dataset/"
GRID_NS = 20_000_000
MAX_SENSOR_GAP_NS = 200_000_000
ACTIVITIES = {"A": "walking", "B": "jogging", "C": "stairs", "D": "sitting", "E": "standing",
    "F": "typing", "G": "teeth", "H": "soup", "I": "chips", "J": "pasta", "K": "drinking",
    "L": "sandwich", "M": "kicking", "O": "catch", "P": "dribbling", "Q": "writing", "R": "clapping", "S": "folding"}


@dataclass
class SensorRun:
    activity: str
    times: list[int]
    values: list[list[float]]


@contextmanager
def open_source(path: Path):
    with zipfile.ZipFile(path) as outer:
        if "wisdm-dataset.zip" in outer.namelist():
            # UCI wraps the original archive. Read only that named member, never extractall.
            with tempfile.TemporaryFile() as temporary, outer.open("wisdm-dataset.zip") as source:
                shutil.copyfileobj(source, temporary)
                temporary.seek(0)
                with zipfile.ZipFile(temporary) as inner:
                    yield inner
        else:
            yield outer


def read_sensor(archive: zipfile.ZipFile, name: str, subject: int) -> tuple[list[SensorRun], Counter]:
    runs = []
    counts = Counter()
    current = None
    with archive.open(name) as binary, io.TextIOWrapper(binary, encoding="utf-8") as stream:
        for line_number, line in enumerate(stream, 1):
            fields = line.strip().rstrip(";").split(",")
            try:
                if len(fields) != 6:
                    raise ValueError("Expected six fields")
                who, activity, timestamp = int(fields[0]), fields[1], int(fields[2])
                values = [float(value) for value in fields[3:]]
                if who != subject:
                    raise ValueError(f"Subject mismatch at {name}:{line_number}")
                if activity not in ACTIVITIES or timestamp < 0 or not all(math.isfinite(value) for value in values):
                    raise ValueError("Invalid activity, timestamp or sensor values")
            except (ValueError, OverflowError):
                counts["invalid_rows"] += 1
                current = None  # Never build a training sequence across corrupt source rows.
                continue
            gap = timestamp - current.times[-1] if current else None
            if current is None or current.activity != activity or gap <= 0 or gap > MAX_SENSOR_GAP_NS:
                if current is not None:
                    counts["sensor_discontinuities"] += 1
                current = SensorRun(activity, [], [])
                runs.append(current)
            current.times.append(timestamp)
            current.values.append(values)
            counts["valid_rows"] += 1
    return runs, counts


def interpolate(run: SensorRun, timestamp: int) -> list[float]:
    index = bisect_left(run.times, timestamp)
    if index < len(run.times) and run.times[index] == timestamp:
        return run.values[index]
    if index == 0 or index == len(run.times):
        raise ValueError("Extrapolation outside real sensor coverage is not permitted")
    left, right = run.times[index - 1], run.times[index]
    if not 0 < right - left <= MAX_SENSOR_GAP_NS:
        raise ValueError("Interpolation across a sensor dropout is not permitted")
    weight = (timestamp - left) / (right - left)
    return [a + (b - a) * weight for a, b in zip(run.values[index - 1], run.values[index])]


def aligned_windows(accel: SensorRun, gyro: SensorRun, limit: int):
    if accel.activity != gyro.activity or len(accel.times) < 2 or len(gyro.times) < 2:
        return
    start = max(accel.times[0], gyro.times[0])
    start = ((start + GRID_NS - 1) // GRID_NS) * GRID_NS
    end = min(accel.times[-1], gyro.times[-1])
    window_count = min(max(0, ((end - start) // GRID_NS + 1) // 5), limit)
    if window_count < 20:
        return
    for window in range(window_count):
        time = start + window * 5 * GRID_NS
        times = [time + offset * GRID_NS for offset in range(5)]
        yield time, [interpolate(accel, t) for t in times], [interpolate(gyro, t) for t in times]


def make_row(subject: int, split: str, accel_run: SensorRun, gyro_run: SensorRun,
             timestamp: int, accel: list[list[float]], gyro: list[list[float]]) -> dict:
    mean = [sum(row[axis] for row in accel) / 5 for axis in range(3)]
    gyro_mean = [sum(row[axis] for row in gyro) / 5 for axis in range(3)]
    participant = f"{DATASET_ID}:user{subject}"
    return {
        "schema_version": 2, "collection_mode": "public_dataset", "label_source": "dataset_annotation",
        "dataset_id": DATASET_ID, "license_status": "CC-BY-4.0", "participant_id": participant,
        "dataset_split": split, "session_id": f"{participant}:{accel_run.activity}:a{accel_run.times[0]}:g{gyro_run.times[0]}",
        "posture": "NOT_PRAYING", "original_activity": ACTIVITIES[accel_run.activity],
        # Static daily-life postures cannot teach an IMU to infer religious intent.
        # Keep them for full-session false-positive evaluation, not pose fine-tuning.
        "pose_training_eligible": accel_run.activity in {"A", "B", "C", "M"},
        "sensor_placement": "pocket", "source_nominal_hz": 20, "sample_rate_hz": 50,
        "resampling": "timestamp_aligned_linear_no_extrapolation", "max_interpolation_gap_ms": 200,
        "acceleration_unit": "m/s^2", "gyroscope_unit": "rad/s",
        "timestamp": timestamp // 1_000_000, "timestamp_origin": "source_monotonic_sensor_ms",
        "accel_x": [row[0] for row in accel], "accel_y": [row[1] for row in accel], "accel_z": [row[2] for row in accel],
        "gyro_x": [row[0] for row in gyro], "gyro_y": [row[1] for row in gyro], "gyro_z": [row[2] for row in gyro],
        "pitch": math.degrees(math.atan2(mean[1], mean[2])), "roll": math.degrees(math.atan2(mean[0], mean[2])),
        "accel_magnitude": math.sqrt(sum(value * value for value in mean)),
        "gyro_magnitude": math.sqrt(sum(value * value for value in gyro_mean)),
    }


def import_wisdm(path: Path, output: Path, *, max_windows_per_activity: int = 200,
                 expected_sha256: str = ARCHIVE_SHA256) -> dict:
    if output.exists():
        raise FileExistsError(f"Refusing to overwrite existing data: {output}")
    if max_windows_per_activity < 20:
        raise ValueError("The activity budget must allow at least one complete 20-window sequence")
    digest = sha256_file(path)
    if digest != expected_sha256:
        raise ValueError("Archive SHA-256 mismatch; review the upstream version before importing")
    output.parent.mkdir(parents=True, exist_ok=True)
    with open_source(path) as archive, tempfile.TemporaryDirectory(prefix=".wisdm-", dir=output.parent) as temporary:
        staging = Path(temporary) / "dataset"
        staging.mkdir()
        subjects = sorted(int(Path(name).name.split("_")[1]) for name in archive.namelist()
            if name.startswith(ROOT + "raw/phone/accel/data_") and name.endswith("_accel_phone.txt"))
        splits = participant_splits(subjects)
        activities = Counter()
        diagnostics = Counter()
        participants = {}
        for subject in subjects:
            acc, acc_counts = read_sensor(archive, ROOT + f"raw/phone/accel/data_{subject}_accel_phone.txt", subject)
            gyro, gyro_counts = read_sensor(archive, ROOT + f"raw/phone/gyro/data_{subject}_gyro_phone.txt", subject)
            diagnostics.update({f"accel_{key}": value for key, value in acc_counts.items()})
            diagnostics.update({f"gyro_{key}": value for key, value in gyro_counts.items()})
            by_activity = defaultdict(list)
            for run in gyro:
                by_activity[run.activity].append(run)
            budget = Counter()
            filename = staging / f"public_{DATASET_ID}_user{subject}.jsonl"
            with filename.open("w", encoding="utf-8") as stream:
                for a in acc:
                    for g in by_activity[a.activity]:
                        remaining = max_windows_per_activity - budget[a.activity]
                        if remaining < 20:
                            break
                        for timestamp, ax, gx in aligned_windows(a, g, remaining):
                            row = make_row(subject, splits[subject], a, g, timestamp, ax, gx)
                            stream.write(json.dumps(row, separators=(",", ":"), allow_nan=False) + "\n")
                            budget[a.activity] += 1
                            activities[ACTIVITIES[a.activity]] += 1
            if budget:
                participants[f"{DATASET_ID}:user{subject}"] = {"split": splits[subject], "windows": sum(budget.values())}
            else:
                filename.unlink()  # Empty file created by this import, never user data.
        generated = sorted(staging.glob("*.jsonl"))
        if not generated or {item["split"] for item in participants.values()} != {"train", "val", "test"}:
            raise ValueError("Usable phone data must cover all three participant-isolated partitions")
        readme = archive.read(ROOT + "README.txt")
        activity_key = archive.read(ROOT + "activity_key.txt")
        manifest = {
            "dataset_id": DATASET_ID, "source_url": SOURCE_URL, "doi": SOURCE_DOI,
            "archive_url": ARCHIVE_URL, "archive_sha256": digest,
            "attribution": "Weiss, G. (2019). WISDM Smartphone and Smartwatch Activity and Biometrics Dataset. UCI Machine Learning Repository.",
            "license_status": "CC-BY-4.0", "license_url": "https://creativecommons.org/licenses/by/4.0/",
            "license_basis": "UCI dataset listing; no conflicting restriction found in bundled README or dataset description",
            "sensor_placement": "pocket", "source_nominal_hz": 20, "output_hz": 50,
            "resampling": "Linear interpolation within same-activity timestamp overlap only; no watch data or extrapolation; gaps >200ms split runs",
            "limitations": "Upsampling adds no measured high-frequency information. Static and hand-only activities are evaluation-only; no prayer labels are supplied.",
            "split_strategy": "participant_isolated", "split_seed": 42, "participants": participants,
            "max_windows_per_activity_per_participant": max_windows_per_activity,
            "windows_per_original_activity": dict(sorted(activities.items())), "total_windows": sum(activities.values()),
            "diagnostics": dict(sorted(diagnostics.items())),
            "files": {file.name: {"sha256": sha256_file(file), "bytes": file.stat().st_size} for file in generated},
        }
        (staging / "SOURCE_README.txt").write_bytes(readme)
        (staging / "SOURCE_ACTIVITY_KEY.txt").write_bytes(activity_key)
        (staging / "public_dataset_manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        staging.rename(output)
        return manifest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, required=True, help="Unmodified UCI WISDM 507 outer ZIP")
    parser.add_argument("--output", type=Path, required=True, help="NEW isolated output directory")
    parser.add_argument("--max-windows-per-activity", type=int, default=200)
    args = parser.parse_args()
    manifest = import_wisdm(args.archive, args.output, max_windows_per_activity=args.max_windows_per_activity)
    print(json.dumps({key: manifest[key] for key in ("dataset_id", "total_windows", "license_status", "diagnostics")}, indent=2))


if __name__ == "__main__":
    main()
