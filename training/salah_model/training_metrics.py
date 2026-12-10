"""Balanced validation metrics and honest pocket-coverage reporting (no test-set tuning)."""

import numpy as np
from feature_engineering import GROUP_SEPARATOR, POSTURE_LABELS


def classification_scores(labels, predictions) -> dict:
    labels, predictions = np.asarray(labels, dtype=np.int32), np.asarray(predictions, dtype=np.int32)
    if labels.shape != predictions.shape or labels.ndim != 1:
        raise ValueError("Expected matching one-dimensional true/predicted label arrays")
    size = len(POSTURE_LABELS)
    if np.any(labels < 0) or np.any(labels >= size) or np.any(predictions < 0) or np.any(predictions >= size):
        raise ValueError("Label index outside the model contract")
    matrix = np.zeros((size, size), dtype=np.int64)
    np.add.at(matrix, (labels, predictions), 1)
    true_positive = np.diag(matrix)
    denominator = matrix.sum(axis=0) + matrix.sum(axis=1)
    f1 = np.divide(2 * true_positive, denominator, out=np.zeros(size, dtype=float), where=denominator != 0)
    return {
        "sequences": int(len(labels)), "accuracy": float(np.mean(labels == predictions)) if len(labels) else None,
        "macro_f1": float(f1.mean()) if len(labels) else None,
        "prayer_macro_f1": float(f1[:-1].mean()) if len(labels) else None,
        "per_class_f1": dict(zip(POSTURE_LABELS, map(float, f1))),
        "per_class_sequences": dict(zip(POSTURE_LABELS, map(int, matrix.sum(axis=1)))),
    }


def session_metadata(samples) -> dict:
    result = {}
    for row in samples:
        current = {"pocket": row.get("pocket_placement", "unknown"), "participant": row.get("participant_id")}
        key = row["session_id"]
        if key in result and result[key] != current:
            raise ValueError("Recording context changes inside one source session")
        result[key] = current
    return result


def scores_by_pocket(labels, predictions, groups, metadata: dict, *, participant_grouped=False) -> dict:
    labels, predictions = np.asarray(labels), np.asarray(predictions)
    if len(groups) != len(labels):
        raise ValueError("Each evaluation sequence needs a source group")
    sessions = []
    for group in groups:
        parts = str(group).split(GROUP_SEPARATOR)
        key = parts[1] if participant_grouped else parts[0]
        if key not in metadata:
            raise ValueError("Evaluation group has no source recording metadata")
        sessions.append(key)
    pockets = np.array([metadata[key]["pocket"] for key in sessions])
    result = {}
    for pocket in ("front_trouser", "shirt_chest", "unknown"):
        mask = pockets == pocket
        scores = classification_scores(labels[mask], predictions[mask])
        matching = {session for session, selected in zip(sessions, mask) if selected}
        scores["sessions"] = len(matching)
        scores["known_participants"] = len({metadata[key]["participant"] for key in matching if metadata[key]["participant"]})
        result[pocket] = scores
    return result
