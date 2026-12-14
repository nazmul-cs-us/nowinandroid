"""Fail-closed quality gates for deploying a Salah posture model."""

import json
import math
from pathlib import Path

from feature_engineering import POSTURE_LABELS as TRAINING_POSTURE_LABELS
from import_wisdm_motion import ARCHIVE_SHA256 as WISDM_ARCHIVE_SHA256


MIN_DEPLOY_TEST_ACCURACY = 0.90
MIN_DEPLOY_CLASS_F1 = 0.60
MIN_DEPLOY_TEST_SEQUENCES_PER_CLASS = 10
# Use the training pipeline's canonical order so a newly appended output class
# cannot be trained while silently escaping the deployment quality gate.
POSTURE_LABELS = tuple(TRAINING_POSTURE_LABELS)


def bounded_score(value) -> float:
    try:
        result = float(value)
        return result if math.isfinite(result) and 0 <= result <= 1 else 0.0
    except (TypeError, ValueError):
        return 0.0


def deployment_quality_issues(report_path: Path) -> list[str]:
    """Return reasons a trained artifact is not trustworthy enough to ship."""
    if not report_path.exists():
        return ["dataset_report.json is missing"]

    with open(report_path) as report_file:
        report = json.load(report_file)

    issues = []
    synthetic = report.get("synthetic_training")
    if synthetic is not None:
        if synthetic.get("allowed_split") != "train" or synthetic.get("evaluation_allowed") is not False:
            issues.append("synthetic source was not restricted to the training partition")
        if synthetic.get("deployment_allowed") is not True:
            issues.append("synthetic motion source is not approved for deployment; independent real-session validation is required")
    dataset = report.get("dataset", {})
    metrics = report.get("metrics") or {}
    if dataset.get("split_strategy") not in {"session_isolated", "participant_isolated"}:
        issues.append("evaluation was not split by independent recording session")

    test_accuracy = bounded_score(metrics.get("test_accuracy", 0.0))
    if test_accuracy <= MIN_DEPLOY_TEST_ACCURACY:
        issues.append(
            f"test accuracy {test_accuracy:.1%} must exceed {MIN_DEPLOY_TEST_ACCURACY:.0%}"
        )

    f1_scores = metrics.get("per_class_f1_test", {})
    for label in POSTURE_LABELS:
        f1 = bounded_score(f1_scores.get(label, 0.0))
        if f1 < MIN_DEPLOY_CLASS_F1:
            issues.append(f"{label} test F1 {f1:.1%} is below {MIN_DEPLOY_CLASS_F1:.0%}")

    test_counts = dataset.get("sequences", {}).get("test", {})
    for label in POSTURE_LABELS:
        count = int(test_counts.get(label, 0))
        if count < MIN_DEPLOY_TEST_SEQUENCES_PER_CLASS:
            issues.append(
                f"{label} has only {count}/{MIN_DEPLOY_TEST_SEQUENCES_PER_CLASS} test sequences"
            )
    if report.get("public_sources"):
        for source in report["public_sources"]:
            if (source.get("dataset_id") != "wisdm_507" or source.get("license_status") != "CC-BY-4.0" or
                    source.get("split_strategy") != "participant_isolated" or
                    source.get("archive_sha256") != WISDM_ARCHIVE_SHA256):
                issues.append("public training source has unapproved license/provenance or participant leakage risk")
        if bounded_score(metrics.get("local_test_accuracy", 0.0)) <= MIN_DEPLOY_TEST_ACCURACY:
            issues.append("local prayer/negative test accuracy is below the deployment threshold")
        local_f1 = metrics.get("local_per_class_f1_test", {})
        local_counts = dataset.get("local_test_sequences", {})
        for label in POSTURE_LABELS:
            if bounded_score(local_f1.get(label, 0.0)) < MIN_DEPLOY_CLASS_F1:
                issues.append(f"{label} local test F1 is below the deployment threshold")
            if int(local_counts.get(label, 0)) < MIN_DEPLOY_TEST_SEQUENCES_PER_CLASS:
                issues.append(f"{label} has too few local test sequences; public negatives cannot replace prayer evaluation")
    required_pockets = report.get("required_pocket_coverage", [])
    if required_pockets:
        if set(required_pockets) != {"front_trouser", "shirt_chest"}:
            issues.append("both supported pocket placements must be evaluated")
        if dataset.get("split_strategy") != "participant_isolated":
            issues.append("general pocket support requires participant-isolated local evaluation")
        pocket_scores = metrics.get("local_test_by_pocket", {})
        for pocket in required_pockets:
            pocket_result = pocket_scores.get(pocket, {})
            if bounded_score(pocket_result.get("accuracy")) <= MIN_DEPLOY_TEST_ACCURACY:
                issues.append(f"{pocket} test accuracy is missing or does not exceed 90%")
            for label in POSTURE_LABELS:
                if int(pocket_result.get("per_class_sequences", {}).get(label, 0)) < MIN_DEPLOY_TEST_SEQUENCES_PER_CLASS:
                    issues.append(f"{pocket}/{label} needs more held-out sequences")
                if bounded_score(pocket_result.get("per_class_f1", {}).get(label)) < MIN_DEPLOY_CLASS_F1:
                    issues.append(f"{pocket}/{label} F1 is missing or below the threshold")
    return issues
