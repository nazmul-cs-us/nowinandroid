import json
import tempfile
import unittest
from pathlib import Path

import numpy as np

from sarm_events import event_features, evaluate, load_events
from feature_engineering import load_jsonl_files


def samples(session="s1", count=180):
    return [{"timestamp": 1000 + i * 100, "session_id": session,
             "accel_x": [float(i)] * 5, "accel_y": [-3.] * 5,
             "accel_z": [2.] * 5} for i in range(count)]


class SarmEventsTest(unittest.TestCase):
    def test_sarm_capture_format_stays_out_of_posture_training_until_verified(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            rows = [dict(row, collection_mode="sarm_event", sarm_event_label="STB",
                         sarm_annotation_status="pending_independent_review") for row in samples()]
            (root / "sarm_event_stb.jsonl").write_text("\n".join(json.dumps(row) for row in rows))
            self.assertEqual(load_jsonl_files(str(root)), [])

            event = {"file": "sarm_event_stb.jsonl", "session_id": "s1", "label": "STB",
                     "start_ms": 1000, "end_ms": 19000, "human_verified": False}
            manifest = root / "manifest.json"
            manifest.write_text(json.dumps({"events": [event]}))
            with self.assertRaises(ValueError):
                load_events(manifest)

            event["human_verified"] = True
            manifest.write_text(json.dumps({"events": [event]}))
            x, y, _ = load_events(manifest)
            self.assertEqual(x.shape, (2, 3))
            self.assertEqual(y.tolist(), ["STB", "STB"])

    def test_overlapping_twelve_second_accelerometer_windows(self):
        actual = event_features(samples())
        np.testing.assert_array_equal(actual, [[119, -3, 2], [179, -3, 2]])

    def test_gap_or_short_event_is_not_fabricated(self):
        data = samples()
        for row in data[90:]:
            row["timestamp"] += 1000
        self.assertEqual(len(event_features(data)), 0)
        self.assertEqual(len(event_features(samples(count=119))), 0)

    def test_unverified_or_overlapping_events_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "sensor.jsonl").write_text("\n".join(json.dumps(row) for row in samples()))
            event = {"file": "sensor.jsonl", "session_id": "s1", "label": "STB",
                     "start_ms": 1000, "end_ms": 19000, "human_verified": False}
            manifest = root / "manifest.json"
            manifest.write_text(json.dumps({"events": [event]}))
            with self.assertRaises(ValueError):
                load_events(manifest)
            event["human_verified"] = True
            manifest.write_text(json.dumps({"events": [event, event]}))
            with self.assertRaises(ValueError):
                load_events(manifest)
            manifest.write_text(json.dumps({"events": [event]}))
            x, y, groups = load_events(manifest)
            self.assertEqual(x.shape, (2, 3))
            self.assertEqual(y.tolist(), ["STB", "STB"])
            self.assertEqual(groups.tolist(), ["s1", "s1"])

    def test_session_split_requires_all_three_labels_in_each_train_fold(self):
        with self.assertRaises(ValueError):
            evaluate(np.ones((3, 3)), np.array(["ST", "STB", "STP"]), np.array(["a", "a", "b"]))
        report = evaluate(np.ones((6, 3)), np.array(["ST", "STB", "STP"] * 2),
                          np.array(["a"] * 3 + ["b"] * 3))
        self.assertEqual(report["split"], "session-isolated")
        self.assertEqual(report["windows"], 6)


if __name__ == "__main__":
    unittest.main()
