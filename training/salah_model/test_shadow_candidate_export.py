"""Shadow exports stay isolated from the active and release model assets."""

import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from export_shadow_candidates import CANDIDATES, export_shadow_candidates


class ShadowCandidateExportTest(unittest.TestCase):
    def test_candidates_are_exported_as_separate_debug_only_assets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            main_assets = root / "app/src/main/assets"
            debug_assets = root / "app/src/demoDebug/assets"
            main_assets.mkdir(parents=True)
            debug_assets.mkdir(parents=True)
            active_model = main_assets / "salah_detector.tflite"
            active_model.write_bytes(b"active main detector")
            existing_debug_model = debug_assets / "salah_detector.tflite"
            existing_debug_model.write_bytes(b"existing v4 diagnostic")

            for experiment_id, _ in CANDIDATES:
                model_dir = root / "training/salah_model/output" / experiment_id
                model_dir.mkdir(parents=True)
                (model_dir / "salah_detector.keras").write_bytes(b"keras source")
                (model_dir / "norm_params.json").write_text(json.dumps({
                    "model_version": 2,
                    "feature_contract_version": 2,
                    "mean": [0.0] * 30,
                    "std": [1.0] * 30,
                    "sequence_length": 20,
                    "features_per_window": 30,
                    "posture_labels": ["QIYAM"],
                }))
                (model_dir / "dataset_report.json").write_text(json.dumps({
                    "metrics": {"test_accuracy": 0.45},
                }))

            def fake_export(_model_path, output_path, *_args):
                Path(output_path).write_bytes(b"shadow tflite " + Path(output_path).name.encode())
                return output_path

            with patch("export_shadow_candidates.export_tflite", side_effect=fake_export), \
                    patch("export_shadow_candidates.validate_artifact_contract") as validate, \
                    patch("export_shadow_candidates.verify_tflite") as verify:
                outputs = export_shadow_candidates(root)

            self.assertEqual(len(outputs), 4)
            self.assertEqual(validate.call_count, 2)
            self.assertEqual(verify.call_count, 2)
            self.assertEqual(active_model.read_bytes(), b"active main detector")
            self.assertEqual(existing_debug_model.read_bytes(), b"existing v4 diagnostic")

            for experiment_id, asset_prefix in CANDIDATES:
                model_file = debug_assets / f"{asset_prefix}.tflite"
                norm_file = debug_assets / f"{asset_prefix}_norm_params.json"
                metadata = json.loads(norm_file.read_text())
                self.assertTrue(metadata["experimental"])
                self.assertTrue(metadata["shadow_only"])
                self.assertEqual(metadata["experiment_id"], experiment_id)
                self.assertEqual(metadata["feature_contract_version"], 2)
                self.assertNotIn("model_version", metadata)
                self.assertEqual(metadata["model_sha256"], hashlib.sha256(model_file.read_bytes()).hexdigest())


if __name__ == "__main__":
    unittest.main()
