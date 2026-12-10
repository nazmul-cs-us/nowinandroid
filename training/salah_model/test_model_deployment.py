"""An explicit experiment must be versioned, labelled, and confined to demoDebug."""

import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from export_tflite import deploy_android_artifacts, next_model_version


class ModelDeploymentTest(unittest.TestCase):
    def fixture(self, root):
        main = root / "app/src/main/assets"
        main.mkdir(parents=True)
        (main / "salah_detector.tflite").write_bytes(b"Keep the regular bundled model")
        (main / "salah_norm_params.json").write_text(json.dumps({"model_version": 2}))
        source = root / "candidate"
        source.mkdir()
        (source / "salah_detector.tflite").write_bytes(b"Unreliable experiment for policy test only")
        (source / "norm_params.json").write_text(json.dumps({"model_version": 2, "posture_labels": ["QIYAM"] * 9}))
        (source / "dataset_report.json").write_text(json.dumps({"metrics": {"test_accuracy": .60, "local_test_accuracy": .42}}))
        return main, source

    def test_unqualified_model_cannot_change_production_assets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            main, source = self.fixture(root)
            original = (main / "salah_detector.tflite").read_bytes()
            with self.assertRaisesRegex(ValueError, "quality gates"):
                deploy_android_artifacts(source / "salah_detector.tflite", source, root)
            self.assertEqual((main / "salah_detector.tflite").read_bytes(), original)
            self.assertFalse((root / "app/src/demoDebug/assets").exists())

    def test_experimental_deployment_is_debug_only_and_records_v3_separate_from_feature_v2(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            main, source = self.fixture(root)
            original = (main / "salah_detector.tflite").read_bytes()
            with patch("export_tflite.validate_artifact_contract") as validate:
                assets = deploy_android_artifacts(source / "salah_detector.tflite", source, root, experimental=True, model_version=3)
            validate.assert_called_once()
            self.assertEqual(assets, root / "app/src/demoDebug/assets")
            self.assertEqual((main / "salah_detector.tflite").read_bytes(), original)
            norm = json.loads((assets / "salah_norm_params.json").read_text())
            self.assertTrue(norm["experimental"])
            self.assertEqual(norm["model_version"], 3)
            self.assertEqual(norm["feature_contract_version"], 2)
            self.assertEqual(norm["experimental_local_test_accuracy"], .42)
            self.assertEqual(norm["model_sha256"], hashlib.sha256((assets / "salah_detector.tflite").read_bytes()).hexdigest())
            history = json.loads((root / "training/salah_model/model_versions.json").read_text())
            self.assertEqual([item["model_version"] for item in history["models"]], [2, 3])
            self.assertEqual(next_model_version(root)[0], 4)
            with self.assertRaises(ValueError):
                next_model_version(root, requested=3)
            self.assertFalse((root / "app/src/prodDebug/assets").exists())
            self.assertFalse((root / "app/src/demoRelease/assets").exists())

    def test_changed_weights_cannot_reuse_a_tracked_model_version(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            _, source = self.fixture(root)
            with patch("export_tflite.validate_artifact_contract"):
                assets = deploy_android_artifacts(source / "salah_detector.tflite", source, root, experimental=True)
            (assets / "salah_detector.tflite").write_bytes(b"Changed without a new version")
            with self.assertRaisesRegex(ValueError, "changed without"):
                next_model_version(root)


if __name__ == "__main__":
    unittest.main()
