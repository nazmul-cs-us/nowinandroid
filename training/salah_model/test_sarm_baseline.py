import unittest

import numpy as np

from sarm_baseline import build_windows, evaluate


def rows(session, label, count=180, participant=None):
    return [{"session_id": session, "participant_id": participant, "timestamp": i * 100,
             "posture": label, "accel_x": [float(i)] * 5,
             "accel_y": [-2.0] * 5, "accel_z": [3.0] * 5} for i in range(count)]


class SarmBaselineTest(unittest.TestCase):
    def test_twelve_seconds_half_overlap_and_maximum_per_axis(self):
        x, y, groups, participants = build_windows(rows("a", "QIYAM"))
        self.assertEqual(x.shape, (2, 3))
        np.testing.assert_array_equal(x[0], [119.0, -2.0, 3.0])
        np.testing.assert_array_equal(x[1], [179.0, -2.0, 3.0])
        self.assertEqual(y.tolist(), ["QIYAM", "QIYAM"])
        self.assertEqual(groups.tolist(), ["a", "a"])
        self.assertFalse(participants)

    def test_label_changes_and_time_gaps_never_stitch_windows(self):
        data = rows("a", "QIYAM", 119) + rows("b", "RUKU", 119)
        self.assertEqual(len(build_windows(data)[0]), 0)
        data = rows("a", "QIYAM", 180)
        for row in data[90:]:
            row["timestamp"] += 1_000
        self.assertEqual(len(build_windows(data)[0]), 0)

    def test_participant_groups_never_mix_with_unknown_identity(self):
        with self.assertRaises(ValueError):
            build_windows(rows("a", "QIYAM", participant="P1") + rows("b", "RUKU"))

    def test_cross_validation_reports_missing_training_classes(self):
        data = rows("a", "QIYAM") + rows("b", "RUKU")
        x, y, groups, _ = build_windows(data)
        report = evaluate(x, y, groups)
        self.assertEqual(report["groups"], 2)
        self.assertTrue(all(fold["missing_train_classes"] for fold in report["folds"]))


if __name__ == "__main__":
    unittest.main()
