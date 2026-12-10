import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import numpy as np

import feature_engineering
from feature_engineering import POSTURE_LABELS, GROUP_SEPARATOR
from prepare_dataset import labeled_prayer_structure, recording_quality_issues
from training_metrics import classification_scores, scores_by_pocket
from deployment_quality import deployment_quality_issues


class BalancedTrainingMetricsTest(unittest.TestCase):
    def test_android_and_python_share_the_complete_prayer_label_contract(self):
        path = Path(__file__).resolve().parents[2] / "app/src/test/resources/salah_review_contract.json"
        for case in json.loads(path.read_text()):
            with self.subTest(case=case["name"]):
                count, invalid, seated = labeled_prayer_structure(case["labels"])
                self.assertEqual(count, case["cycles"])
                self.assertEqual(count == case["target"] and not invalid and seated, case["complete"])
                rows = [{"collection_mode": "live", "human_reviewed": True, "posture": pose,
                         "target_rakah_count": case["target"]} for pose in case["labels"]]
                self.assertEqual(not recording_quality_issues(rows), case["complete"])

    def test_background_heavy_accuracy_cannot_win_over_balanced_prayer_class_performance(self):
        true = np.array(list(range(8)) + [8] * 92)
        background_only = np.full(100, 8)
        balanced = true.copy()
        balanced[8:48] = 0
        background_scores = classification_scores(true, background_only)
        balanced_scores = classification_scores(true, balanced)
        self.assertGreater(background_scores["accuracy"], balanced_scores["accuracy"])
        self.assertLess(background_scores["macro_f1"], balanced_scores["macro_f1"])

    def test_missing_pocket_coverage_is_not_invented_or_reported_as_zero_accuracy(self):
        groups = np.array([f"person{GROUP_SEPARATOR}recording{GROUP_SEPARATOR}QIYAM{GROUP_SEPARATOR}1000"])
        scores = scores_by_pocket([0], [0], groups, {"recording": {"pocket": "shirt_chest", "participant": "P01"}}, participant_grouped=True)
        self.assertEqual(scores["shirt_chest"]["accuracy"], 1.0)
        self.assertIsNone(scores["front_trouser"]["accuracy"])
        self.assertEqual(scores["front_trouser"]["sequences"], 0)
        self.assertEqual(scores["shirt_chest"]["known_participants"], 1)

    def test_overlapping_sequences_reuse_features_without_changing_their_values(self):
        from test_training_contract import make_sample
        samples = [make_sample("capture", "QIYAM", 1000 + i * 100) for i in range(30)]
        original = feature_engineering.extract_window_features
        expected = np.stack([original(row) for row in samples[:20]])
        with patch.object(feature_engineering, "extract_window_features", wraps=original) as extract:
            x, _ = feature_engineering.create_sequences(samples, stride=3)
            self.assertEqual(extract.call_count, 30)
        np.testing.assert_array_equal(x[0], expected)

    def test_causal_windows_keep_brief_transitions_and_never_include_future_samples(self):
        from test_training_contract import make_sample
        labels = ["QIYAM"] * 25 + ["GOING_TO_SUJUD"] * 5 + ["SUJUD"] * 25
        samples = [{**make_sample("natural", label, 1000 + index * 100), "accel_x": [float(index)] * 5}
                   for index, label in enumerate(labels)]
        _, uniform_y = feature_engineering.create_sequences(samples, stride=1)
        x, causal_y = feature_engineering.create_sequences(samples, stride=1, sequence_policy="causal")
        transition = feature_engineering.POSTURE_TO_INDEX["GOING_TO_SUJUD"]
        self.assertNotIn(transition, uniform_y)
        self.assertEqual(int(np.sum(causal_y == transition)), 5)
        for start, window in enumerate(x):
            np.testing.assert_array_equal(window[:, 0], np.arange(start, start + 20))
            self.assertEqual(causal_y[start], feature_engineering.POSTURE_TO_INDEX[labels[start + 19]])
        counts = feature_engineering.usable_session_counts(samples, sequence_policy="causal", stride=1)
        self.assertEqual(counts["GOING_TO_SUJUD"], 1)

    def test_causal_windows_do_not_stitch_context_across_recording_gaps(self):
        from test_training_contract import make_sample
        samples = [make_sample("gapped", "QIYAM", 1000 + index * 100) for index in range(10)]
        samples += [make_sample("gapped", "GOING_TO_SUJUD", 10000 + index * 100) for index in range(5)]
        x, y = feature_engineering.create_sequences(samples, sequence_policy="causal", stride=1)
        self.assertEqual(x.shape, (0, 20, 30))
        self.assertEqual(len(y), 0)

    def test_drafts_never_enter_the_training_pool_even_if_the_original_mode_was_guided(self):
        from test_training_contract import make_sample
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "salah_guided_draft.jsonl"
            path.write_text(json.dumps({**make_sample("capture", "QIYAM", 1000), "review_status": "draft"}) + "\n")
            self.assertEqual(feature_engineering.load_jsonl_files(folder), [])

    def test_both_pockets_need_their_own_qualified_held_out_results(self):
        report = {"dataset": {"split_strategy": "participant_isolated", "sequences": {"test": {label: 10 for label in POSTURE_LABELS}}},
                  "metrics": {"test_accuracy": .95, "per_class_f1_test": {label: .8 for label in POSTURE_LABELS}},
                  "required_pocket_coverage": ["front_trouser", "shirt_chest"]}
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "report.json"
            path.write_text(json.dumps(report))
            self.assertTrue(any("front_trouser" in issue for issue in deployment_quality_issues(path)))
            report["metrics"]["local_test_by_pocket"] = {pocket: {"accuracy": .95,
                "per_class_f1": {label: .8 for label in POSTURE_LABELS},
                "per_class_sequences": {label: 10 for label in POSTURE_LABELS}} for pocket in report["required_pocket_coverage"]}
            path.write_text(json.dumps(report))
            self.assertEqual(deployment_quality_issues(path), [])

    def test_validation_callback_only_scores_the_supplied_local_validation_inputs(self):
        from training_callbacks import LocalValidationMetrics
        class FakeModel:
            def __call__(self, features, training=False):
                self.calls.append(features.copy())
                self.assert_training = training
                return np.eye(9)[features[:, 0].astype(int)]
            def __init__(self):
                self.calls = []
        model = FakeModel()
        features, labels = np.arange(9).reshape(-1, 1), np.arange(9)
        callback = LocalValidationMetrics(features, labels, batch_size=4)
        callback.set_model(model)
        logs = {}
        callback.on_epoch_end(0, logs)
        self.assertEqual(logs["val_local_macro_f1"], 1.0)
        self.assertEqual(logs["val_local_prayer_macro_f1"], 1.0)
        self.assertFalse(model.assert_training)
        np.testing.assert_array_equal(np.concatenate(model.calls), features)


if __name__ == "__main__":
    unittest.main()
