"""
Export trained salah detector model to TFLite format for on-device inference.

Usage:
    python export_tflite.py --model_dir ../output
    python export_tflite.py --model_dir ../output --quantize
"""

import argparse
import json
import os
import sys
import hashlib
import shutil
import tempfile
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import tensorflow as tf
from tensorflow import keras
from deployment_quality import deployment_quality_issues


def export_tflite(
    model_path: str,
    output_path: str,
    quantize: bool = False,
    representative_data: np.ndarray = None
) -> str:
    """
    Convert Keras model to TFLite format.

    Args:
        model_path: Path to saved Keras model
        output_path: Output .tflite file path
        quantize: Whether to apply int8 quantization
        representative_data: Sample data for quantization calibration

    Returns:
        Path to the exported .tflite file
    """
    print(f"Loading model from {model_path}...")
    model = keras.models.load_model(model_path)

    # Convert via a concrete function: from_keras_model on a re-loaded Keras 3
    # model loses batch-norm variable values ("missing attribute 'value'" /
    # "Failed to infer result type(s)" in the MLIR converter).
    input_shape = list(model.inputs[0].shape)
    input_shape[0] = 1
    run_model = tf.function(lambda x: model(x))
    concrete_func = run_model.get_concrete_function(
        tf.TensorSpec(input_shape, tf.float32)
    )
    converter = tf.lite.TFLiteConverter.from_concrete_functions([concrete_func], run_model)

    if quantize:
        print("Applying int8 quantization...")
        converter.optimizations = [tf.lite.Optimize.DEFAULT]

        if representative_data is not None:
            def representative_dataset():
                for i in range(min(100, len(representative_data))):
                    sample = representative_data[i:i+1].astype(np.float32)
                    yield [sample]

            converter.representative_dataset = representative_dataset
            converter.target_spec.supported_ops = [
                tf.lite.OpsSet.TFLITE_BUILTINS_INT8
            ]
            converter.inference_input_type = tf.float32  # Keep float I/O for easier integration
            converter.inference_output_type = tf.float32
            print("Using full int8 quantization with representative dataset")
        else:
            print("Using dynamic range quantization (no representative data)")
    else:
        print("No quantization (float32)")

    tflite_model = converter.convert()

    # Save
    with open(output_path, 'wb') as f:
        f.write(tflite_model)

    size_mb = len(tflite_model) / (1024 * 1024)
    print(f"\nExported TFLite model: {output_path}")
    print(f"Model size: {size_mb:.2f} MB")

    return output_path


def verify_tflite(tflite_path: str, test_data: np.ndarray = None):
    """Verify the TFLite model works correctly."""
    print(f"\nVerifying TFLite model: {tflite_path}")

    interpreter = tf.lite.Interpreter(model_path=tflite_path)
    interpreter.allocate_tensors()

    input_details = interpreter.get_input_details()
    output_details = interpreter.get_output_details()
    # Allocation alone doesn't prove the graph can execute. This is a numerical
    # smoke check, not an accuracy claim or substitute for held-out sensor data.
    smoke = np.zeros(input_details[0]["shape"], dtype=np.float32)
    interpreter.set_tensor(input_details[0]["index"], smoke)
    interpreter.invoke()
    probabilities = interpreter.get_tensor(output_details[0]["index"])
    if not np.all(np.isfinite(probabilities)):
        raise ValueError("TFLite inference produced non-finite output")

    print(f"Input shape:  {input_details[0]['shape']}")
    print(f"Input dtype:  {input_details[0]['dtype']}")
    print(f"Output shape: {output_details[0]['shape']}")
    print(f"Output dtype: {output_details[0]['dtype']}")

    if test_data is not None and len(test_data) > 0:
        # Run inference on a sample
        sample = test_data[0:1].astype(np.float32)
        interpreter.set_tensor(input_details[0]['index'], sample)
        interpreter.invoke()
        output = interpreter.get_tensor(output_details[0]['index'])

        from feature_engineering import POSTURE_LABELS
        predicted_idx = output[0].argmax()
        confidence = output[0][predicted_idx]
        print(f"\nTest inference:")
        print(f"  Predicted: {POSTURE_LABELS[predicted_idx]} ({confidence:.2%})")
        print(f"  All probabilities: {dict(zip(POSTURE_LABELS, [f'{p:.2%}' for p in output[0]]))}")

        # Benchmark inference time
        import time
        times = []
        for _ in range(100):
            start = time.perf_counter()
            interpreter.set_tensor(input_details[0]['index'], sample)
            interpreter.invoke()
            interpreter.get_tensor(output_details[0]['index'])
            times.append((time.perf_counter() - start) * 1000)

        print(f"\nInference benchmark (100 runs):")
        print(f"  Mean: {np.mean(times):.2f} ms")
        print(f"  Median: {np.median(times):.2f} ms")
        print(f"  P95: {np.percentile(times, 95):.2f} ms")

    print("\nTFLite model verified successfully!")


def validate_artifact_contract(tflite_path: Path, norm: dict) -> None:
    from feature_engineering import POSTURE_LABELS, FEATURES_PER_WINDOW
    labels = norm.get("posture_labels", [])
    if not labels or labels != POSTURE_LABELS[:len(labels)] or norm.get("feature_contract_version", norm.get("model_version")) != 2:
        raise ValueError("Unsupported model version or output label order")
    features, length = norm.get("features_per_window"), norm.get("sequence_length", 0)
    mean, std = np.asarray(norm.get("mean", [])), np.asarray(norm.get("std", []))
    if (features != FEATURES_PER_WINDOW or length <= 0 or mean.shape != (features,) or std.shape != (features,) or
            not np.all(np.isfinite(mean)) or not np.all(np.isfinite(std)) or not np.all(std > 0)):
        raise ValueError("Invalid normalisation contract")
    interpreter = tf.lite.Interpreter(model_path=str(tflite_path))
    interpreter.allocate_tensors()
    if (interpreter.get_input_details()[0]["shape"].tolist() != [1, length, features] or
            interpreter.get_output_details()[0]["shape"].tolist() != [1, len(labels)]):
        raise ValueError("TFLite tensors do not match the normalisation/label metadata")


def next_model_version(repo_root: Path, requested: int | None = None) -> tuple[int, dict]:
    registry = repo_root / "training/salah_model/model_versions.json"
    history = json.loads(registry.read_text()) if registry.exists() else {"schema_version": 1, "models": []}
    if history.get("schema_version") != 1 or not isinstance(history.get("models"), list):
        raise ValueError("Unknown model version registry format")
    versions = [item["model_version"] for item in history["models"]]
    if len(set(versions)) != len(versions) or any(not isinstance(version, int) or version < 1 for version in versions):
        raise ValueError("Invalid or duplicate model versions")
    for variant in ("main", "demoDebug"):
        assets = repo_root / f"app/src/{variant}/assets"
        norm_file, model_file = assets / "salah_norm_params.json", assets / "salah_detector.tflite"
        if norm_file.exists() and model_file.exists():
            previous = json.loads(norm_file.read_text())
            version = previous.get("model_version", 0)
            actual_digest = hashlib.sha256(model_file.read_bytes()).hexdigest()
            tracked = next((item for item in history["models"] if item["model_version"] == version), None)
            if tracked is not None and tracked.get("model_sha256") != actual_digest:
                raise ValueError(f"Bundled model v{version} changed without a new tracked version")
            if version > 0 and version not in versions:
                history["models"].append({"model_version": version,
                    "feature_contract_version": previous.get("feature_contract_version", version),
                    "experimental": previous.get("experimental", False), "asset_variant": variant,
                    "experiment_id": previous.get("experiment_id", "legacy-bundled-model"),
                    "model_sha256": actual_digest})
                versions.append(version)
    latest = max(versions, default=0)
    version = requested if requested is not None else latest + 1
    if version <= latest:
        raise ValueError(f"Model version must increase beyond {latest}; refusing to reuse a tracked number")
    return version, history


def deploy_android_artifacts(tflite_path: Path, model_dir: Path, repo_root: Path, *, experimental: bool = False,
                            model_version: int | None = None) -> Path:
    """Failed candidates can only override demoDebug assets, never the main/release model."""
    norm = json.loads((model_dir / "norm_params.json").read_text())
    report_path = model_dir / "dataset_report.json"
    report = json.loads(report_path.read_text())
    issues = deployment_quality_issues(report_path)
    if issues and not experimental:
        raise ValueError("Production quality gates failed: " + "; ".join(issues))
    validate_artifact_contract(tflite_path, norm)
    version, history = next_model_version(repo_root, model_version)
    digest = hashlib.sha256(tflite_path.read_bytes()).hexdigest()
    norm.update({"model_version": version, "feature_contract_version": 2,
                 "experimental": experimental, "experiment_id": model_dir.name, "model_sha256": digest})
    report.update({"experimental": experimental, "deployment_mode": "demo_debug_experimental" if experimental else "production",
                   "model_version": version, "feature_contract_version": 2,
                   "quality_gate_passed": not issues, "deployment_quality_issues": issues, "model_sha256": digest})
    if experimental:
        local_accuracy = report.get("metrics", {}).get("local_test_accuracy", report.get("metrics", {}).get("test_accuracy"))
        norm["experimental_local_test_accuracy"] = local_accuracy
    assets = repo_root / "app/src" / ("demoDebug" if experimental else "main") / "assets"
    assets.mkdir(parents=True, exist_ok=True)
    # Each replacement is atomic. The model hash in norm metadata also prevents
    # an interrupted bundle update from loading a mismatched model/metadata pair.
    with tempfile.TemporaryDirectory(prefix=".salah-export-", dir=assets.parent) as temporary:
        staging = Path(temporary)
        shutil.copy2(tflite_path, staging / "salah_detector.tflite")
        (staging / "salah_norm_params.json").write_text(json.dumps(norm, indent=2) + "\n")
        (staging / "last_training_report.json").write_text(json.dumps(report, indent=2) + "\n")
        for name in ("salah_detector.tflite", "salah_norm_params.json", "last_training_report.json"):
            (staging / name).replace(assets / name)
    history["models"].append({"model_version": version, "feature_contract_version": 2,
        "experimental": experimental, "asset_variant": "demoDebug" if experimental else "main",
        "experiment_id": model_dir.name, "model_sha256": digest,
        "normalisation_sha256": hashlib.sha256((assets / "salah_norm_params.json").read_bytes()).hexdigest(),
        "local_test_accuracy": report.get("metrics", {}).get("local_test_accuracy", report.get("metrics", {}).get("test_accuracy")),
        "quality_gate_passed": not issues, "deployed_at_utc": datetime.now(timezone.utc).isoformat()})
    registry = repo_root / "training/salah_model/model_versions.json"
    registry.parent.mkdir(parents=True, exist_ok=True)
    temporary = registry.with_suffix(".json.new")
    temporary.write_text(json.dumps(history, indent=2) + "\n")
    temporary.replace(registry)
    print(f"Model v{version} · feature contract v2 · {'EXPERIMENTAL' if experimental else 'validated'}")
    return assets


def main():
    parser = argparse.ArgumentParser(description="Export salah detector to TFLite")
    parser.add_argument("--model_dir", type=str, default="../output",
                        help="Directory containing trained model")
    parser.add_argument("--output", type=str, default=None,
                        help="Output .tflite path (default: model_dir/salah_detector.tflite)")
    parser.add_argument("--quantize", action="store_true",
                        help="Apply int8 quantization")
    parser.add_argument("--data_dir", type=str, default="../data",
                        help="Data directory for representative dataset (quantization)")
    parser.add_argument("--deploy", action="store_true",
                        help="Copy TFLite model to Android assets directory")
    parser.add_argument("--force-deploy", action="store_true",
                        help="With --deploy, install a marked experiment into demoDebug assets ONLY; main/release assets are never overridden")
    parser.add_argument("--model-version", type=int, default=None,
                        help="Optional monotonically increasing deployment version; auto-increments the registry otherwise")

    args = parser.parse_args()
    if args.force_deploy and not args.deploy:
        parser.error("--force-deploy requires --deploy and is restricted to a demoDebug experiment")

    model_dir = Path(args.model_dir)
    model_path = model_dir / "salah_detector.keras"

    if not model_path.exists():
        # Try best_model
        model_path = model_dir / "best_model.keras"
        if not model_path.exists():
            print(f"Model not found in {model_dir}")
            sys.exit(1)

    if args.deploy and not args.force_deploy:
        issues = deployment_quality_issues(model_dir / "dataset_report.json")
        if issues:
            print("Refusing to deploy: the model did not pass production quality gates:")
            for issue in issues:
                print(f"  - {issue}")
            print("An explicitly requested --force-deploy targets demoDebug only, never production assets.")
            sys.exit(2)

    output_path = args.output or str(model_dir / "salah_detector.tflite")

    # Load test data for verification if available
    processed_dir = Path(args.data_dir) / "processed"
    test_data = None
    if (processed_dir / "X_sequences.npy").exists():
        X = np.load(processed_dir / "X_sequences.npy")
        # Load normalization params
        norm_path = model_dir / "norm_params.json"
        if norm_path.exists():
            with open(norm_path) as f:
                norm = json.load(f)
            mean = np.array(norm["mean"])
            std = np.array(norm["std"])
            std[std < 1e-7] = 1.0
            X = (X - mean) / std
        test_data = X

    # Export
    representative_data = test_data if args.quantize else None
    export_tflite(str(model_path), output_path, args.quantize, representative_data)

    # Verify
    verify_tflite(output_path, test_data)

    # Deploy to Android assets
    if args.deploy:
        assets = deploy_android_artifacts(Path(output_path), model_dir, Path(__file__).resolve().parents[2],
            experimental=args.force_deploy, model_version=args.model_version)
        print(f"\n{'EXPERIMENTAL demo-debug only' if args.force_deploy else 'Validated deployment'}: {assets}")

    print("\nDone!")


if __name__ == "__main__":
    main()
