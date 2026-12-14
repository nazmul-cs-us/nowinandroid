import hashlib
import json
from pathlib import Path
import tempfile
import unittest

import numpy as np

from synthetic_training import append_synthetic_training, load_synthetic_training
from deployment_quality import deployment_quality_issues
from feature_engineering import POSTURE_LABELS


class SyntheticTrainingTest(unittest.TestCase):
    def fixture(self, root):
        root = Path(root); (root / 'features').mkdir()
        path = root / 'features' / 'synthetic-session.npz'
        np.savez_compressed(path, X=np.full((12, 20, 30), 4, dtype=np.float32),
            y=np.arange(12, dtype=np.int64) % 9, synthetic=True, evaluation_allowed=False,
            dataset_split='train', group_id='synthetic-shared', session_id=path.stem)
        manifest = dict(synthetic=True, training_only=True, dataset_split='train', evaluation_allowed=False,
            deployment_allowed=False, source_motion_recording=None, feature_contract_version=2,
            sequence_length=20, all_variants_share_group='synthetic-shared', files=[
                dict(path='features/'+path.name, sha256=hashlib.sha256(path.read_bytes()).hexdigest())])
        (root / 'manifest.json').write_text(json.dumps(manifest))
        return manifest

    def test_caps_counts_weights_and_uses_real_statistics_without_mutating_inputs(self):
        with tempfile.TemporaryDirectory() as d:
            self.fixture(d)
            real_x = np.zeros((8, 20, 30), dtype=np.float32); real_y = np.zeros(8, dtype=np.int64)
            x, y, weights, summary = append_synthetic_training(real_x, real_y, d, np.ones(30), np.full(30, 2))
            self.assertEqual((10, 20, 30), x.shape)
            np.testing.assert_array_equal(x[:8], real_x)
            np.testing.assert_allclose(x[8:], 1.5)
            np.testing.assert_allclose(weights[:8], 1)
            np.testing.assert_allclose(weights[8:], .2)
            np.testing.assert_array_equal(real_x, 0)
            np.testing.assert_array_equal(real_y, 0)
            self.assertFalse(summary['evaluation_allowed'])
            self.assertFalse(summary['deployment_allowed'])
            self.assertEqual('train', summary['allowed_split'])

    def test_rejects_evaluation_permissions_hash_changes_and_wrong_contract(self):
        with tempfile.TemporaryDirectory() as d:
            m = self.fixture(d); path = Path(d) / 'manifest.json'
            for key, value in [('evaluation_allowed', True), ('dataset_split', 'test'), ('sequence_length', 10)]:
                changed = dict(m); changed[key] = value; path.write_text(json.dumps(changed))
                with self.assertRaises(ValueError): load_synthetic_training(d, 2)
            path.write_text(json.dumps(m))
            next((Path(d) / 'features').glob('*.npz')).write_bytes(b'changed')
            with self.assertRaises(ValueError): load_synthetic_training(d, 2)

    def test_rejects_paths_outside_dataset_and_excessive_synthetic_influence(self):
        with tempfile.TemporaryDirectory() as d:
            m = self.fixture(d)
            m['files'][0]['path'] = 'features/../../outside.npz'
            (Path(d) / 'manifest.json').write_text(json.dumps(m))
            with self.assertRaises(ValueError): load_synthetic_training(d, 2)
            with self.assertRaises(ValueError): append_synthetic_training(np.zeros((8,20,30)),np.zeros(8),d,np.zeros(30),np.ones(30),weight=1)

    def test_sampling_is_seeded_and_not_a_validation_split(self):
        with tempfile.TemporaryDirectory() as d:
            self.fixture(d)
            a, ya, meta = load_synthetic_training(d, 3, seed=42)
            b, yb, _ = load_synthetic_training(d, 3, seed=42)
            np.testing.assert_array_equal(a, b); np.testing.assert_array_equal(ya, yb)
            self.assertEqual(3, len(a))
            self.assertEqual('synthetic-shared', meta['source_group'])

    def test_high_window_scores_cannot_override_an_unapproved_synthetic_source(self):
        with tempfile.TemporaryDirectory() as d:
            report = dict(dataset=dict(split_strategy='participant_isolated',
                sequences=dict(test={label: 20 for label in POSTURE_LABELS})),
                metrics=dict(test_accuracy=.99, per_class_f1_test={label:.9 for label in POSTURE_LABELS}))
            path = Path(d) / 'report.json'
            path.write_text(json.dumps(report))
            self.assertEqual([], deployment_quality_issues(path))
            report['synthetic_training'] = dict(allowed_split='train', evaluation_allowed=False, deployment_allowed=False)
            path.write_text(json.dumps(report))
            self.assertTrue(any('not approved for deployment' in issue for issue in deployment_quality_issues(path)))


if __name__ == '__main__': unittest.main()
