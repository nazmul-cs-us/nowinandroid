"""Export the two December 22 models as demoDebug-only shadow assets.

Run from the repository root:
    .venv-salah-public/bin/python training/salah_model/export_shadow_candidates.py

The generated assets have unique names, are marked experimental, and never replace
the active detector or enter main/release assets. Their output is diagnostic only.
"""

import hashlib
import json
from pathlib import Path
import tempfile

from export_tflite import export_tflite, validate_artifact_contract, verify_tflite


REPO_ROOT = Path(__file__).resolve().parents[2]
CANDIDATES = (
    ("false_positive_candidate_20261222", "salah_shadow_false_positive_candidate_20261222"),
    ("no_augmentation_candidate_20261222", "salah_shadow_no_augmentation_candidate_20261222"),
)


def export_shadow_candidates(repo_root: Path = REPO_ROOT) -> list[Path]:
    source_root = repo_root / "training/salah_model/output"
    assets_dir = repo_root / "app/src/demoDebug/assets"
    assets_dir.mkdir(parents=True, exist_ok=True)
    exported: list[Path] = []

    # Convert and validate both models before replacing any existing shadow files.
    with tempfile.TemporaryDirectory(prefix=".salah-shadow-export-", dir=assets_dir.parent) as temp_dir:
        staging = Path(temp_dir)
        staged_files: list[tuple[Path, Path]] = []
        for experiment_id, asset_prefix in CANDIDATES:
            model_dir = source_root / experiment_id
            keras_model = model_dir / "salah_detector.keras"
            norm_file = model_dir / "norm_params.json"
            if not keras_model.is_file() or not norm_file.is_file():
                raise FileNotFoundError(f"Missing model or normalization metadata for {experiment_id}")

            tflite_file = staging / f"{asset_prefix}.tflite"
            export_tflite(str(keras_model), str(tflite_file))
            norm = json.loads(norm_file.read_text())
            validate_artifact_contract(tflite_file, norm)
            verify_tflite(str(tflite_file))

            digest = hashlib.sha256(tflite_file.read_bytes()).hexdigest()
            # These are unnumbered shadow experiments, not model deployments.
            norm.pop("model_version", None)
            norm.update({
                "feature_contract_version": 2,
                "experimental": True,
                "shadow_only": True,
                "experiment_id": experiment_id,
                "model_sha256": digest,
            })
            report = json.loads((model_dir / "dataset_report.json").read_text())
            metrics = report.get("metrics", {})
            local_accuracy = metrics.get("local_test_accuracy", metrics.get("test_accuracy"))
            if isinstance(local_accuracy, (int, float)):
                norm["experimental_local_test_accuracy"] = local_accuracy

            norm_staged = staging / f"{asset_prefix}_norm_params.json"
            norm_staged.write_text(json.dumps(norm, indent=2) + "\n")
            staged_files.extend([
                (tflite_file, assets_dir / tflite_file.name),
                (norm_staged, assets_dir / norm_staged.name),
            ])

        for staged, destination in staged_files:
            staged.replace(destination)
            exported.append(destination)

    return exported


if __name__ == "__main__":
    for path in export_shadow_candidates():
        print(path.relative_to(REPO_ROOT))
