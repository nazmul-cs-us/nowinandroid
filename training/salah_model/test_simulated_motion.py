import contextlib
import io
import json
from pathlib import Path
import tempfile
import unittest

import numpy as np

from feature_engineering import extract_window_features, load_jsonl_files, validate_training_sample
from simulate_raw_motion import GRAVITY, kinematic_imu, prayer_phases, simulate_session, window_row, write_dataset


class SimulatedMotionTest(unittest.TestCase):
    def test_four_rakahs_have_two_distinct_prostrations_each_and_seated_finish(self):
        phases = prayer_phases(4, np.random.default_rng(42), 1.0)
        for rakah in range(1, 5):
            sujud = [p for p in phases if p['rakah'] == rakah and p['label'] == 'SUJUD']
            self.assertEqual([1, 2], [p['prostration'] for p in sujud])
        self.assertEqual(2, sum(p['label'] == 'TASHAHHUD' for p in phases))
        self.assertEqual('TASHAHHUD', phases[-2]['label'])

    def test_static_phone_keeps_gravity_and_zero_gyro(self):
        r = np.repeat(np.eye(3)[None], 100, axis=0)
        a, g = kinematic_imu(r, np.zeros((100, 3)))
        np.testing.assert_allclose(a, np.tile([0, 0, GRAVITY], (100, 1)))
        np.testing.assert_allclose(g, 0)

    def test_gyro_follows_the_same_rotation_not_independent_random_motion(self):
        t = np.arange(500) / 50
        angle = .3 * t
        r = np.zeros((len(t), 3, 3))
        r[:, 0, 0] = np.cos(angle); r[:, 0, 1] = -np.sin(angle)
        r[:, 1, 0] = np.sin(angle); r[:, 1, 1] = np.cos(angle); r[:, 2, 2] = 1
        a, g = kinematic_imu(r, np.zeros((len(t), 3)))
        np.testing.assert_allclose(np.linalg.norm(a, axis=1), GRAVITY, atol=1e-8)
        np.testing.assert_allclose(g[2:-2, 2], .3, atol=1e-5)

    def test_seeded_streams_are_finite_reproducible_and_have_fixed_sample_spacing(self):
        one, two = simulate_session(42), simulate_session(42)
        np.testing.assert_array_equal(one['accel'], two['accel'])
        np.testing.assert_array_equal(one['gyro'], two['gyro'])
        np.testing.assert_allclose(np.diff(one['t']), .02)
        self.assertTrue(np.isfinite(one['accel']).all())
        self.assertTrue(np.isfinite(one['gyro']).all())
        self.assertGreater(np.linalg.norm(one['gyro'], axis=1).max(), .1)

    def test_windows_recompute_summaries_and_use_the_real_feature_contract(self):
        session = simulate_session(42)
        row = window_row(session, 300, 'synthetic-test')
        self.assertIsNone(validate_training_sample(row))
        features = extract_window_features(row)
        self.assertEqual((30,), features.shape)
        self.assertTrue(np.isfinite(features).all())
        am = session['accel'][1500:1505].mean(axis=0)
        self.assertAlmostEqual(float(np.linalg.norm(am)), row['accel_magnitude'])
        self.assertTrue(row['synthetic'])
        self.assertFalse(row['human_reviewed'])
        self.assertEqual('synthetic', row['collection_mode'])
        self.assertFalse(row['evaluation_allowed'])

    def test_export_refuses_overwrites_and_default_training_loader_rejects_synthetic(self):
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory) / 'new'
            manifest = write_dataset(out, sessions=1)
            self.assertGreater(manifest['totals']['raw_samples'], 1000)
            self.assertIsNone(manifest['source_motion_recording'])
            npz = np.load(next((out / 'features').glob('*.npz')))
            self.assertEqual((20, 30), npz['X'].shape[1:])
            self.assertEqual('train', str(npz['dataset_split']))
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual([], load_jsonl_files(str(out / 'windows')))
            original = (out / 'manifest.json').read_bytes()
            with self.assertRaises(FileExistsError):
                write_dataset(out, sessions=1)
            self.assertEqual(original, (out / 'manifest.json').read_bytes())


if __name__ == '__main__':
    unittest.main()
