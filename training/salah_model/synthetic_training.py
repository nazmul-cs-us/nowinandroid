"""Explicit, capped synthetic supplementation AFTER the real-data split.

Nothing in this module can supply validation/test partitions. Real training
statistics normalize synthetic features; synthetic rows never fit that scaler.
"""

import hashlib
import json
from pathlib import Path
import zipfile

import numpy as np

from feature_engineering import NUM_CLASSES, FEATURES_PER_WINDOW


def load_synthetic_training(directory, limit, sequence_length=20, seed=42):
    directory = Path(directory).resolve()
    manifest_path = directory / "manifest.json"
    manifest_bytes = manifest_path.read_bytes()
    manifest = json.loads(manifest_bytes)
    if not (manifest.get("synthetic") is True and manifest.get("training_only") is True and
            manifest.get("dataset_split") == "train" and manifest.get("evaluation_allowed") is False and
            manifest.get("deployment_allowed") is False and manifest.get("source_motion_recording") is None):
        raise ValueError("Synthetic source must explicitly be training-only, with evaluation/deployment prohibited")
    if manifest.get("feature_contract_version") != 2 or manifest.get("sequence_length") != sequence_length:
        raise ValueError("Synthetic feature/sequence contract does not match this experiment")
    group = manifest.get("all_variants_share_group")
    if not isinstance(group, str) or not group.strip():
        raise ValueError("Synthetic variants need one shared source group")
    entries = [entry for entry in manifest.get("files", []) if str(entry.get("path", "")).startswith("features/")]
    if not entries or len(entries) > 100 or limit < 1:
        raise ValueError("A bounded, nonempty synthetic feature source and positive sample limit are required")
    if len({e["path"] for e in entries}) != len(entries):
        raise ValueError("Duplicate synthetic feature entries")
    rng = np.random.default_rng(seed)
    quota = max(1, int(np.ceil(limit / len(entries))))
    features, targets, sources = [], [], []
    for entry in entries:
        relative = Path(entry["path"])
        path = (directory / relative).resolve()
        if relative.is_absolute() or len(relative.parts) != 2 or relative.parts[0] != "features" or path.suffix != ".npz" or not path.is_relative_to(directory):
            raise ValueError("Synthetic feature path escapes its source")
        if path.stat().st_size > 40_000_000 or hashlib.sha256(path.read_bytes()).hexdigest() != entry.get("sha256"):
            raise ValueError("Synthetic feature hash/size verification failed")
        with zipfile.ZipFile(path) as archive:
            if sum(info.file_size for info in archive.infolist()) > 200_000_000:
                raise ValueError("Uncompressed synthetic feature source is too large")
        with np.load(path, allow_pickle=False) as data:
            if not (data["synthetic"].item() is True and data["evaluation_allowed"].item() is False and
                    str(data["dataset_split"].item()) == "train" and str(data["group_id"].item()) == group and
                    str(data["session_id"].item()) == path.stem):
                raise ValueError("Synthetic tensor provenance does not match its training-only manifest")
            x, y = data["X"], data["y"]
            if (x.ndim != 3 or x.shape[1:] != (sequence_length, FEATURES_PER_WINDOW) or
                    y.ndim != 1 or len(x) != len(y) or not len(x) or y.dtype.kind not in "iu" or
                    not np.isfinite(x).all() or not np.isin(y, range(NUM_CLASSES)).all()):
                raise ValueError("Invalid synthetic tensors or class labels")
            indices = rng.choice(len(x), min(quota, len(x)), replace=False)
            features.append(x[indices].astype(np.float32))
            targets.append(y[indices].astype(np.int64))
            sources.append(dict(path=entry["path"], sha256=entry["sha256"], available_sequences=len(x)))
    x, y = np.concatenate(features), np.concatenate(targets)
    keep = rng.permutation(len(x))[:limit]
    x, y = x[keep], y[keep]
    summary = dict(manifest_sha256=hashlib.sha256(manifest_bytes).hexdigest(),
                   source_group=group, source_files=sources, used_sequences=len(x),
                   per_class_sequences={str(label): int((y == label).sum()) for label in range(NUM_CLASSES)},
                   allowed_split="train", synthetic=True, evaluation_allowed=False, deployment_allowed=False,
                   source_motion_recording=None, normalization_source="real_training_only")
    return x, y, summary


def append_synthetic_training(real_x, real_y, directory, mean, std, *, weight=.2, max_ratio=.25, seed=42):
    if not 0 < weight <= .5 or not 0 < max_ratio <= .5:
        raise ValueError("Synthetic sample weight and count ratio must each be in (0, 0.5]")
    mean, std = np.asarray(mean), np.asarray(std)
    if mean.shape != (FEATURES_PER_WINDOW,) or std.shape != mean.shape or not np.isfinite(mean).all() or not np.isfinite(std).all() or not (std > 0).all():
        raise ValueError("Finite real-training normalization statistics are required")
    limit = int(len(real_x) * max_ratio)
    if limit < 1:
        raise ValueError("Real training set is too small for this synthetic sample cap")
    synthetic_x, synthetic_y, summary = load_synthetic_training(directory, limit, real_x.shape[1], seed)
    normalized = (synthetic_x - mean) / std
    if not np.isfinite(normalized).all():
        raise ValueError("Synthetic normalization produced non-finite input")
    weights = np.concatenate((np.ones(len(real_x), dtype=np.float32),
                              np.full(len(normalized), weight, dtype=np.float32)))
    summary.update(sample_weight=weight, max_count_ratio=max_ratio, real_training_sequences=len(real_x))
    return np.concatenate((real_x, normalized)), np.concatenate((real_y, synthetic_y)), weights, summary
