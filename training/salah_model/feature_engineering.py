"""
Feature engineering for salah posture detection.

Extracts 30 statistical features from each 100ms sensor window (5 samples of accel + gyro).
Groups consecutive windows into sequences for temporal modeling.

Input:  JSONL files from phone data collection
Output: NumPy arrays ready for model training
"""

import json
import math
import numpy as np
import os
from prepare_dataset import recording_quality_issues
from itertools import combinations
from pathlib import Path
from typing import List, Tuple, Dict, Optional


# Posture labels matching the Android enum
# Must stay byte-identical to SalahPosture.classificationLabels, in the same order:
# SalahDetectionEngine refuses to load a model whose labels are not a prefix of that list,
# so the index of an existing class can never change. Append only.
#
# NOT_PRAYING is the negative class — walking, sitting, driving, stairs, phone on a desk.
# Without it the model must assign every window to some prayer posture, so ordinary
# movement is reported as prayer. It is one broad class on purpose: the app only needs
# prayer vs not-prayer. Record one activity per take so a specific negative can still be
# isolated by session id.
POSTURE_LABELS = [
    "QIYAM", "RUKU", "GOING_TO_SUJUD", "SUJUD", "JALSA", "TASHAHHUD",
    "QIYAM_RISING", "RISING_TO_QIYAM", "NOT_PRAYING",
]

# The eight that make up a prayer. Rak'ah counting and "is this a complete session"
# questions are about these, never about the negative class.
PRAYER_POSTURE_LABELS = POSTURE_LABELS[:8]
POSTURE_TO_INDEX = {p: i for i, p in enumerate(POSTURE_LABELS)}
NUM_CLASSES = len(POSTURE_LABELS)

# Feature extraction constants
SEQUENCE_LENGTH = 20  # 20 windows x 100ms = 2 seconds
FEATURES_PER_WINDOW = 30
WINDOW_SIZE = 5
MAX_SEQUENCE_GAP_MS = 400
GROUP_SEPARATOR = "\x1f"
SENSOR_ARRAY_FIELDS = (
    "accel_x", "accel_y", "accel_z", "gyro_x", "gyro_y", "gyro_z",
)
SUMMARY_FIELDS = ("pitch", "roll", "accel_magnitude", "gyro_magnitude")


def validate_training_sample(sample: dict) -> Optional[str]:
    """Return None for a model-compatible JSONL row, otherwise an error string."""
    if not isinstance(sample, dict):
        return "row is not a JSON object"
    if sample.get("posture") not in POSTURE_TO_INDEX:
        return "unknown posture label"
    if not isinstance(sample.get("session_id"), str) or not sample["session_id"].strip():
        return "missing session_id"
    participant = sample.get("participant_id")
    if participant is not None and (not isinstance(participant, str) or not participant.strip()):
        return "invalid participant_id"
    if sample.get("pocket_placement", "unknown") not in {"unknown", "front_trouser", "shirt_chest"}:
        return "unknown pocket_placement"
    timestamp = sample.get("timestamp")
    if not isinstance(timestamp, (int, float)) or not math.isfinite(timestamp):
        return "invalid timestamp"

    for field in SENSOR_ARRAY_FIELDS:
        values = sample.get(field)
        if not isinstance(values, list) or len(values) != WINDOW_SIZE:
            return f"{field} must contain exactly {WINDOW_SIZE} values"
        if any(not isinstance(value, (int, float)) or not math.isfinite(value) for value in values):
            return f"{field} contains a non-finite value"

    for field in SUMMARY_FIELDS:
        value = sample.get(field)
        if not isinstance(value, (int, float)) or not math.isfinite(value):
            return f"missing or invalid {field}"
    return None


def load_jsonl_files(data_dir: str) -> List[dict]:
    """Load reviewed, schema-valid JSONL rows from a directory."""
    samples = []
    data_path = Path(data_dir)

    jsonl_files = sorted(data_path.glob("*.jsonl"))
    if not jsonl_files:
        print(f"No JSONL files found in {data_dir}")
        return samples

    for filepath in jsonl_files:
        # The app marks and renames a live file only after Review & Label.
        # Never let provisional model-generated labels silently become ground truth.
        if filepath.name.startswith("salah_live_"):
            print(f"Skipping {filepath.name}: pending in-app review")
            continue
        print(f"Loading {filepath.name}...")
        line_count = 0
        invalid_count = 0
        provenance_count = 0
        file_samples = []
        with open(filepath, 'r') as f:
            for line_number, line in enumerate(f, start=1):
                line = line.strip()
                if not line:
                    continue
                try:
                    sample = json.loads(line)
                except json.JSONDecodeError as exc:
                    invalid_count += 1
                    if invalid_count <= 3:
                        print(f"  Skipping line {line_number}: invalid JSON ({exc.msg})")
                    continue

                error = validate_training_sample(sample)
                if error is not None:
                    invalid_count += 1
                    if invalid_count <= 3:
                        print(f"  Skipping line {line_number}: {error}")
                    continue

                # Live labels originate from the model under evaluation. They become
                # ground truth only after an explicit in-app human review. Check row
                # metadata as well as the filename so a rename cannot bypass this gate.
                collection_mode = sample.get("collection_mode")
                if collection_mode not in {"manual", "guided", "live"}:
                    provenance_count += 1
                    if provenance_count <= 3:
                        print(f"  Skipping line {line_number}: missing/unknown collection_mode")
                    continue
                is_live_origin = collection_mode == "live"
                is_reviewed_file = filepath.name.startswith("salah_reviewed_")
                if (is_live_origin or is_reviewed_file) and sample.get("human_reviewed") is not True:
                    provenance_count += 1
                    if provenance_count <= 3:
                        print(f"  Skipping line {line_number}: live label is not human-reviewed")
                    continue

                # Tag provenance for the dataset report (underscore key so it
                # cannot collide with recorded sensor fields).
                sample["_source_file"] = filepath.name
                file_samples.append(sample)
                line_count += 1
        quality = recording_quality_issues(file_samples) if file_samples else []
        if quality:
            print(f"  Skipping file pending source review: {'; '.join(quality)}")
            line_count = 0
        else:
            samples.extend(file_samples)
        skipped_parts = []
        if invalid_count:
            skipped_parts.append(f"{invalid_count} invalid")
        if provenance_count:
            skipped_parts.append(f"{provenance_count} unreviewed live")
        suffix = f", skipped {', '.join(skipped_parts)}" if skipped_parts else ""
        print(f"  Loaded {line_count} samples{suffix}")

    print(f"\nTotal samples: {len(samples)}")
    return samples


def extract_window_features(sample: dict) -> np.ndarray:
    """
    Extract 30 features from a single 100ms sensor window.

    Features:
     0-2:   accel_mean_x, accel_mean_y, accel_mean_z
     3-5:   accel_std_x, accel_std_y, accel_std_z
     6-7:   accel_mag_mean, accel_mag_var
     8-10:  gyro_mean_x, gyro_mean_y, gyro_mean_z
     11-13: gyro_std_x, gyro_std_y, gyro_std_z
     14-15: gyro_mag_mean, gyro_mag_var
     16-17: pitch_mean, pitch_var (from precomputed pitch)
     18-19: roll_mean, roll_var (from precomputed roll)
     20-21: accel_min, accel_max (magnitude range)
     22-23: gyro_min, gyro_max (magnitude range)
     24:    pitch_range (max - min of per-sample pitch across window)
     25:    roll_range (max - min of per-sample roll across window)
     26:    accel_magnitude (precomputed by Android)
     27:    gyro_magnitude (precomputed by Android)
     28:    accel_energy (sum of squares / N)
     29:    gyro_energy (sum of squares / N)
    """
    ax = np.array(sample["accel_x"], dtype=np.float32)
    ay = np.array(sample["accel_y"], dtype=np.float32)
    az = np.array(sample["accel_z"], dtype=np.float32)
    gx = np.array(sample["gyro_x"], dtype=np.float32)
    gy = np.array(sample["gyro_y"], dtype=np.float32)
    gz = np.array(sample["gyro_z"], dtype=np.float32)

    # Accelerometer statistics
    accel_mean = np.array([ax.mean(), ay.mean(), az.mean()])
    accel_std = np.array([ax.std(), ay.std(), az.std()])

    # Accelerometer magnitude per sample
    accel_mag = np.sqrt(ax**2 + ay**2 + az**2)
    accel_mag_mean = accel_mag.mean()
    accel_mag_var = accel_mag.var()

    # Gyroscope statistics
    gyro_mean = np.array([gx.mean(), gy.mean(), gz.mean()])
    gyro_std = np.array([gx.std(), gy.std(), gz.std()])

    # Gyroscope magnitude per sample
    gyro_mag = np.sqrt(gx**2 + gy**2 + gz**2)
    gyro_mag_mean = gyro_mag.mean()
    gyro_mag_var = gyro_mag.var()

    # Pitch and roll (use precomputed values, compute variance from raw)
    pitch = float(sample.get("pitch", 0))
    roll = float(sample.get("roll", 0))

    # Per-sample pitch/roll for variance
    pitches = np.degrees(np.arctan2(ay, az))
    rolls = np.degrees(np.arctan2(ax, az))
    pitch_var = pitches.var()
    roll_var = rolls.var()

    # Min/max ranges
    accel_min = accel_mag.min()
    accel_max = accel_mag.max()
    gyro_min = gyro_mag.min()
    gyro_max = gyro_mag.max()

    # Precomputed values from Android
    accel_magnitude = float(sample.get("accel_magnitude", accel_mag_mean))
    gyro_magnitude = float(sample.get("gyro_magnitude", gyro_mag_mean))

    # Energy (sum of squares / N)
    accel_energy = (ax**2 + ay**2 + az**2).mean()
    gyro_energy = (gx**2 + gy**2 + gz**2).mean()

    # Pitch/roll range (max - min across window samples)
    pitch_range = pitches.max() - pitches.min()
    roll_range = rolls.max() - rolls.min()

    features = np.array([
        accel_mean[0], accel_mean[1], accel_mean[2],   # 0-2
        accel_std[0], accel_std[1], accel_std[2],       # 3-5
        accel_mag_mean, accel_mag_var,                   # 6-7
        gyro_mean[0], gyro_mean[1], gyro_mean[2],       # 8-10
        gyro_std[0], gyro_std[1], gyro_std[2],           # 11-13
        gyro_mag_mean, gyro_mag_var,                     # 14-15
        pitch, pitch_var,                                 # 16-17
        roll, roll_var,                                   # 18-19
        accel_min, accel_max,                             # 20-21
        gyro_min, gyro_max,                               # 22-23
        pitch_range, roll_range,                          # 24-25
        accel_magnitude, gyro_magnitude,                  # 26-27
        accel_energy, gyro_energy,                        # 28-29
    ], dtype=np.float32)

    return features


def create_sequences(
    samples: List[dict],
    sequence_length: int = SEQUENCE_LENGTH,
    stride: int = 3,
    return_groups: bool = False,
    group_by_participant: bool = False,
    sequence_policy: str = "uniform",
):
    """
    Group consecutive windows into fixed-length sequences for temporal modeling.

    Args:
        samples: List of JSONL sample dicts (sorted by timestamp within session)
        sequence_length: Number of windows per sequence (default 20 = 2 seconds)
        stride: Step size between sequences (default 3 = 300ms, 85% overlap). The
            short transition classes only occupy a few seconds per session, so a
            coarser stride leaves too few held-out sequences to evaluate them.

    Returns:
        X: (N, sequence_length, FEATURES_PER_WINDOW) feature sequences
        y: (N,) integer labels
        groups: (N,) session ids when return_groups=True
    """
    if sequence_policy == "causal":
        return create_causal_sequences(samples, sequence_length, stride, return_groups, group_by_participant)
    if sequence_policy != "uniform":
        raise ValueError("Unknown sequence policy")
    # Group samples by session
    sessions: Dict[str, List[dict]] = {}
    for s in samples:
        sid = s.get("session_id", "unknown")
        sessions.setdefault(sid, []).append(s)

    X_list = []
    y_list = []
    group_list = []

    for session_id, session_samples in sessions.items():
        if len({sample.get("pocket_placement", "unknown") for sample in session_samples}) != 1:
            raise ValueError("One recording cannot change pocket-placement metadata midway")
        participant_ids = {sample.get("participant_id") for sample in session_samples}
        if group_by_participant and (len(participant_ids) != 1 or not next(iter(participant_ids))):
            raise ValueError("Every recording needs one consistent participant_id for participant-isolated evaluation")
        split_group = next(iter(participant_ids)) if group_by_participant else session_id
        # Sort by timestamp within session
        session_samples.sort(key=lambda x: x["timestamp"])

        # Group consecutive samples with the same posture
        i = 0
        while i < len(session_samples):
            posture = session_samples[i]["posture"]
            if posture not in POSTURE_TO_INDEX:
                i += 1
                continue

            # Collect consecutive samples with same posture
            group = []
            while i < len(session_samples) and session_samples[i]["posture"] == posture:
                if group:
                    gap_ms = session_samples[i]["timestamp"] - group[-1]["timestamp"]
                    if gap_ms <= 0 or gap_ms > MAX_SEQUENCE_GAP_MS:
                        break
                group.append(session_samples[i])
                i += 1

            # Create sequences from this posture group
            if len(group) >= sequence_length:
                # Adjacent sequences overlap heavily. Extract each real window
                # once, not twenty times, while preserving the exact feature contract.
                group_features = np.array([extract_window_features(window) for window in group], dtype=np.float32)
                group_parts = (split_group, session_id, posture, str(group[0]["timestamp"])) if group_by_participant else (
                    session_id, posture, str(group[0]["timestamp"]))
                group_id = GROUP_SEPARATOR.join(group_parts)
                for start in range(0, len(group) - sequence_length + 1, stride):
                    X_list.append(group_features[start:start + sequence_length])
                    y_list.append(POSTURE_TO_INDEX[posture])
                    group_list.append(group_id)

    if not X_list:
        print("Warning: No sequences could be created. Need more data.")
        empty_x = np.array([]).reshape(0, sequence_length, FEATURES_PER_WINDOW)
        empty_y = np.array([])
        if return_groups:
            return empty_x, empty_y, np.array([])
        return empty_x, empty_y

    X = np.array(X_list, dtype=np.float32)
    y = np.array(y_list, dtype=np.int32)

    print(f"\nCreated {len(X)} sequences of length {sequence_length}")
    print(f"Feature shape: {X.shape}")
    print(f"Label distribution:")
    for label, name in enumerate(POSTURE_LABELS):
        count = (y == label).sum()
        print(f"  {name}: {count} ({100*count/len(y):.1f}%)")

    if return_groups:
        groups = np.array(group_list)
        print(f"Unique session groups: {len(np.unique(groups))}")
        return X, y, groups

    return X, y


def continuous_runs(samples):
    """Preserve real past context, but never cross gaps or unrecognised labels."""
    run = []
    for sample in sorted(samples, key=lambda row: row["timestamp"]):
        if sample.get("posture") not in POSTURE_TO_INDEX:
            if run:
                yield run
            run = []
            continue
        if run and not 0 < sample["timestamp"] - run[-1]["timestamp"] <= MAX_SEQUENCE_GAP_MS:
            yield run
            run = []
        run.append(sample)
    if run:
        yield run


def causal_session_units(samples, group_by_participant):
    sessions = {}
    for sample in samples:
        sessions.setdefault(sample["session_id"], []).append(sample)
    for session, rows in sessions.items():
        if len({row.get("pocket_placement", "unknown") for row in rows}) != 1:
            raise ValueError("One recording cannot change pocket-placement metadata midway")
        people = {row.get("participant_id") for row in rows}
        if group_by_participant and (len(people) != 1 or not next(iter(people))):
            raise ValueError("Every recording needs one consistent participant_id")
        yield session, next(iter(people)) if group_by_participant else session, rows


def create_causal_sequences(samples, sequence_length=SEQUENCE_LENGTH, stride=3, return_groups=False, group_by_participant=False):
    if sequence_length <= 0 or stride <= 0:
        raise ValueError("Sequence length and stride must be positive")
    features, labels, groups = [], [], []
    for session, unit, rows in causal_session_units(samples, group_by_participant):
        for run in continuous_runs(rows):
            if len(run) < sequence_length:
                continue
            raw_features = np.array([extract_window_features(row) for row in run], dtype=np.float32)
            for start in range(0, len(run) - sequence_length + 1, stride):
                target = run[start + sequence_length - 1]["posture"]
                features.append(raw_features[start:start + sequence_length])
                labels.append(POSTURE_TO_INDEX[target])
                parts = (unit, session, target, str(run[0]["timestamp"])) if group_by_participant else (session, target, str(run[0]["timestamp"]))
                groups.append(GROUP_SEPARATOR.join(parts))
    x = np.array(features, dtype=np.float32).reshape(-1, sequence_length, FEATURES_PER_WINDOW)
    y = np.array(labels, dtype=np.int32)
    print(f"\nCreated {len(y)} causal sequences; targets use the last window, not future data")
    return (x, y, np.array(groups)) if return_groups else (x, y)


def usable_session_counts(
    samples: List[dict],
    sequence_length: int = SEQUENCE_LENGTH,
    group_by_participant: bool = False,
    sequence_policy: str = "uniform",
    stride: int = 3,
) -> Dict[str, int]:
    """Count independent sessions that can yield a sequence for each class.

    This intentionally avoids feature extraction so the trainer can reject an
    incomplete dataset before expanding a long recording into thousands of
    overlapping feature sequences.
    """
    if sequence_policy == "causal":
        if sequence_length <= 0 or stride <= 0:
            raise ValueError("Sequence length and stride must be positive")
        usable = {label: set() for label in POSTURE_LABELS}
        for _, unit, rows in causal_session_units(samples, group_by_participant):
            for run in continuous_runs(rows):
                for start in range(0, len(run) - sequence_length + 1, stride):
                    usable[run[start + sequence_length - 1]["posture"]].add(unit)
        return {label: len(units) for label, units in usable.items()}
    if sequence_policy != "uniform":
        raise ValueError("Unknown sequence policy")
    sessions: Dict[str, List[dict]] = {}
    for sample in samples:
        sessions.setdefault(sample["session_id"], []).append(sample)

    usable: Dict[str, set] = {label: set() for label in POSTURE_LABELS}
    for session_id, session_samples in sessions.items():
        participant_ids = {sample.get("participant_id") for sample in session_samples}
        if group_by_participant and (len(participant_ids) != 1 or not next(iter(participant_ids))):
            raise ValueError("Every recording needs one consistent participant_id")
        split_group = next(iter(participant_ids)) if group_by_participant else session_id
        session_samples.sort(key=lambda sample: sample["timestamp"])
        run_label: Optional[str] = None
        run_length = 0
        previous_timestamp: Optional[float] = None

        def finish_run() -> None:
            if run_label in usable and run_length >= sequence_length:
                usable[run_label].add(split_group)

        for sample in session_samples:
            label = sample["posture"]
            timestamp = sample["timestamp"]
            continues = (
                label == run_label
                and previous_timestamp is not None
                and 0 < timestamp - previous_timestamp <= MAX_SEQUENCE_GAP_MS
            )
            if continues:
                run_length += 1
            else:
                finish_run()
                run_label = label
                run_length = 1
            previous_timestamp = timestamp
        finish_run()

    return {label: len(session_ids) for label, session_ids in usable.items()}


def session_ids_from_groups(groups: np.ndarray) -> np.ndarray:
    """Return the split unit: participant when known, otherwise source session."""
    return np.array([str(group).split(GROUP_SEPARATOR, 1)[0] for group in groups])


def assign_sessions_to_splits(
    y: np.ndarray,
    groups: np.ndarray,
    random_state: int = 42,
    test_ratio: float = 0.15,
    val_ratio: float = 0.15,
) -> Tuple[set, set, set]:
    """Assign whole recording sessions to train/validation/test.

    Overlapping sequences and every posture from one recording stay in exactly one
    partition. Candidate shuffles are tried until every partition contains all model
    labels; callers should first ensure each label appears in at least three sessions.
    Participant-level isolation additionally requires collecting a participant id.
    """
    session_ids = session_ids_from_groups(groups)
    unique_sessions = np.unique(session_ids)
    if len(unique_sessions) < 3:
        raise ValueError("Need at least 3 independent recording sessions")

    test_count = max(1, int(round(len(unique_sessions) * test_ratio)))
    val_count = max(1, int(round(len(unique_sessions) * val_ratio)))
    while test_count + val_count >= len(unique_sessions):
        if test_count >= val_count and test_count > 1:
            test_count -= 1
        elif val_count > 1:
            val_count -= 1
        else:
            break

    required_labels = set(range(NUM_CLASSES))
    # Retained for API compatibility. Candidate selection below is exhaustive and
    # deterministic, so quality no longer depends on a lucky random shuffle.
    _ = random_state

    # How many sessions a partition needs is a property of the data, not of the ratios.
    # A prayer recording never contains NOT_PRAYING and a negative take never contains a
    # posture, so no single session holds every label and a one-session test partition can
    # never satisfy the requirement below. Rather than fail, grow the held-out partitions
    # until they can cover every class, keeping train the majority.
    max_holdout = max(1, (len(unique_sessions) - 1) // 2)
    total_sequences = len(y)
    target_fractions = (1.0 - test_ratio - val_ratio, val_ratio, test_ratio)
    while test_count <= max_holdout and val_count <= max_holdout:
        best_split = None
        best_score = float("inf")
        all_sessions = set(unique_sessions)
        labels_by_session = {
            session: set(y[session_ids == session])
            for session in unique_sessions
        }
        sequence_counts = {
            session: int((session_ids == session).sum())
            for session in unique_sessions
        }

        def labels_for(selected) -> set:
            labels = set()
            for session in selected:
                labels.update(labels_by_session[session])
            return labels

        # At current dataset sizes this is a few hundred thousand small set
        # combinations, fast enough to guarantee the best valid split. The old
        # random search frequently missed the only good arrangement.
        for test_tuple in combinations(unique_sessions, test_count):
            test_sessions = set(test_tuple)
            if labels_for(test_sessions) != required_labels:
                continue
            remaining = sorted(all_sessions - test_sessions)
            for val_tuple in combinations(remaining, val_count):
                val_sessions = set(val_tuple)
                if labels_for(val_sessions) != required_labels:
                    continue
                train_sessions = all_sessions - test_sessions - val_sessions
                if labels_for(train_sessions) != required_labels:
                    continue

                split_sessions = (train_sessions, val_sessions, test_sessions)
                # A session can be seconds or tens of minutes long. Returning the
                # first label-valid shuffle can therefore put most sequences in a
                # held-out partition. Pick the valid assignment closest to the
                # requested sequence ratios, while retaining whole-session isolation.
                actual_fractions = tuple(
                    sum(sequence_counts[session] for session in selected) / total_sequences
                    for selected in split_sessions
                )
                score = sum(
                    (actual - target) ** 2
                    for actual, target in zip(actual_fractions, target_fractions)
                )
                if score < best_score:
                    best_score = score
                    best_split = split_sessions
        if best_split is not None:
            return best_split
        test_count += 1
        val_count += 1

    raise ValueError(
        "Could not create session-isolated splits containing every posture; "
        "collect more complete guided sessions (and, for NOT_PRAYING, more negative takes: "
        "every partition needs at least one)"
    )


def extract_single_window_features(samples: List[dict]) -> Tuple[np.ndarray, np.ndarray]:
    """
    Extract features from individual windows (no sequencing).
    Useful for simple classifiers or initial exploration.

    Returns:
        X: (N, FEATURES_PER_WINDOW) features
        y: (N,) integer labels
    """
    X_list = []
    y_list = []

    for sample in samples:
        posture = sample.get("posture", "")
        if posture not in POSTURE_TO_INDEX:
            continue
        features = extract_window_features(sample)
        X_list.append(features)
        y_list.append(POSTURE_TO_INDEX[posture])

    X = np.array(X_list, dtype=np.float32)
    y = np.array(y_list, dtype=np.int32)

    print(f"\nExtracted {len(X)} single-window features")
    print(f"Feature shape: {X.shape}")
    print(f"Label distribution:")
    for label, name in enumerate(POSTURE_LABELS):
        count = (y == label).sum()
        pct = 100 * count / len(y) if len(y) > 0 else 0
        print(f"  {name}: {count} ({pct:.1f}%)")

    return X, y


def normalize_features(X_train: np.ndarray, X_val: np.ndarray) -> Tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    """
    Z-score normalize features using training set statistics.

    Returns:
        X_train_norm, X_val_norm, mean, std
    """
    original_shape = X_train.shape

    if X_train.ndim == 3:
        # Sequence data: (N, seq_len, features)
        flat = X_train.reshape(-1, X_train.shape[-1])
    else:
        flat = X_train

    mean = flat.mean(axis=0)
    std = flat.std(axis=0)
    std[std < 1e-7] = 1.0  # Avoid division by zero

    if X_train.ndim == 3:
        X_train_norm = (X_train - mean) / std
        X_val_norm = (X_val - mean) / std
    else:
        X_train_norm = (X_train - mean) / std
        X_val_norm = (X_val - mean) / std

    return X_train_norm, X_val_norm, mean, std


if __name__ == "__main__":
    import sys

    data_dir = sys.argv[1] if len(sys.argv) > 1 else "../data"

    print("=" * 60)
    print("Salah Posture Detection - Feature Engineering")
    print("=" * 60)

    # Load data
    samples = load_jsonl_files(data_dir)
    if not samples:
        print("No data found. Collect data using the app first.")
        sys.exit(1)

    # Extract single-window features
    X_single, y_single = extract_single_window_features(samples)

    # Create sequences
    X_seq, y_seq, group_seq = create_sequences(samples, return_groups=True)

    # Save processed data
    output_dir = Path(data_dir) / "processed"
    output_dir.mkdir(exist_ok=True)

    np.save(output_dir / "X_single.npy", X_single)
    np.save(output_dir / "y_single.npy", y_single)
    np.save(output_dir / "X_sequences.npy", X_seq)
    np.save(output_dir / "y_sequences.npy", y_seq)
    np.save(output_dir / "groups_sequences.npy", group_seq)

    print(f"\nSaved processed data to {output_dir}")
    print(f"  X_single: {X_single.shape}")
    print(f"  X_sequences: {X_seq.shape}")
    print(f"  groups_sequences: {group_seq.shape}")
