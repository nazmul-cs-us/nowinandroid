import unittest
import numpy as np

from circular_feature_engineering import circular_statistics, extract_circular_candidate_features
from feature_engineering import extract_window_features


class CircularFeatureEngineeringTest(unittest.TestCase):
    def test_wrapping_is_not_a_360_degree_rotation(self):
        center, variance, spread = circular_statistics([178, 179, -180, -179, -178])
        self.assertAlmostEqual(abs(center), 180)
        self.assertAlmostEqual(variance, 2)
        self.assertAlmostEqual(spread, 4)

    def test_legacy_contract_is_unchanged_and_candidate_is_explicit(self):
        angles = np.radians([178, 179, -180, -179, -178])
        sample = dict(accel_x=np.sin(angles).tolist(), accel_y=[-9.7]*5, accel_z=np.cos(angles).tolist(),
                      gyro_x=[0]*5, gyro_y=[0]*5, gyro_z=[0]*5, pitch=-90, roll=180,
                      accel_magnitude=9.8, gyro_magnitude=0)
        before = extract_window_features(sample)
        corrected = extract_circular_candidate_features(sample)
        self.assertGreater(before[25], 350)
        self.assertAlmostEqual(corrected[25], 4, places=4)
        self.assertAlmostEqual(corrected[18], 0, places=4)
        self.assertLess(corrected[19], -.99)
        np.testing.assert_array_equal(before, extract_window_features(sample))
        unchanged = [i for i in range(30) if i not in (16, 17, 18, 19, 24, 25)]
        np.testing.assert_array_equal(before[unchanged], corrected[unchanged])

    def test_invalid_angles_are_rejected(self):
        for values in ([], [float("nan")], [float("inf")]):
            with self.assertRaises(ValueError):
                circular_statistics(values)


if __name__ == "__main__":
    unittest.main()
