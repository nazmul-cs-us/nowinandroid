"""Public motion data must stay non-prayer, participant-isolated, and non-deployable."""

import json
import math
from pathlib import Path
import tempfile
import unittest
import zipfile

from import_public_motion import ACTIVITIES, GRAVITY, import_hapt, participant_splits, sha256_file


class PublicMotionImportTest(unittest.TestCase):
    def fixture(self, root: Path, *, overlap=False, truncate_gyro=False) -> Path:
        archive = root / "source.zip"
        with zipfile.ZipFile(archive, "w") as output:
            output.writestr("README.txt", "Research source. Any commercial use is prohibited.")
            output.writestr("activity_labels.txt", "\n".join(f"{key} {value}" for key, value in ACTIVITIES.items()))
            labels = []
            for experiment in range(1, 7):
                subject = (experiment + 1) // 2
                accel = "\n".join(f"{1 + index / 1000} 0 0" for index in range(110))
                gyro = "\n".join("0.1 0.2 0.3" for _ in range(105 if truncate_gyro else 110))
                output.writestr(f"RawData/acc_exp{experiment:02d}_user{subject:02d}.txt", accel)
                output.writestr(f"RawData/gyro_exp{experiment:02d}_user{subject:02d}.txt", gyro)
                labels.append(f"{experiment} {subject} 5 6 105")
                if overlap:
                    labels.append(f"{experiment} {subject} 4 100 110")
            output.writestr("RawData/labels.txt", "\n".join(labels))
            output.writestr("../../must_not_be_extracted.txt", "Unsafe ZIP member must never be extracted")
        return archive

    def do_import(self, archive, output, **kwargs):
        return import_hapt(archive, output, research_only=True, expected_sha256=sha256_file(archive), **kwargs)

    def test_converts_real_units_and_exact_nonoverlapping_windows_without_creating_prayer_labels(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = self.fixture(root)
            manifest = self.do_import(archive, root / "converted")
            rows = [json.loads(line) for file in (root / "converted").glob("*.jsonl") for line in file.read_text().splitlines()]
            self.assertEqual(len(rows), 120)
            self.assertEqual(manifest["total_windows"], 120)
            self.assertEqual({row["posture"] for row in rows}, {"NOT_PRAYING"})
            self.assertEqual({row["collection_mode"] for row in rows}, {"public_dataset"})
            self.assertFalse(any(row.get("human_reviewed") for row in rows))
            first = next(row for row in rows if row["session_id"].endswith("exp01:segment6:activity5"))
            self.assertAlmostEqual(first["accel_x"][0], 1.005 * GRAVITY)
            self.assertAlmostEqual(first["gyro_y"][0], .2)
            self.assertEqual(first["timestamp"], 100)
            self.assertEqual(first["sensor_placement"], "waist")
            self.assertEqual(first["original_activity"], "STANDING")
            self.assertFalse(first["deployment_allowed"])
            self.assertAlmostEqual(first["gyro_magnitude"], math.sqrt(.14))
            self.assertTrue((root / "converted" / "SOURCE_README.txt").exists())
            self.assertFalse((root.parent / "must_not_be_extracted.txt").exists())
            sessions = {}
            for row in rows:
                sessions.setdefault(row["session_id"], []).append(row["timestamp"])
            self.assertEqual(len(sessions), 6)
            self.assertTrue(all(b - a == 100 for times in sessions.values() for a, b in zip(times, times[1:])))

    def test_all_recordings_of_each_participant_share_one_partition(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            manifest = self.do_import(self.fixture(root), root / "converted")
            splits = {}
            for file in (root / "converted").glob("*.jsonl"):
                for line in file.read_text().splitlines():
                    row = json.loads(line)
                    splits.setdefault(row["participant_id"], set()).add(row["dataset_split"])
            self.assertTrue(all(len(values) == 1 for values in splits.values()))
            self.assertEqual({next(iter(values)) for values in splits.values()}, {"train", "val", "test"})
            self.assertEqual({key: next(iter(values)) for key, values in splits.items()}, manifest["participants"])

    def test_rejects_unacknowledged_terms_a_changed_archive_and_overwriting_existing_data(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            archive = self.fixture(root)
            with self.assertRaisesRegex(ValueError, "research_only"):
                import_hapt(archive, root / "converted")
            with self.assertRaisesRegex(ValueError, "SHA-256"):
                import_hapt(archive, root / "converted", research_only=True, expected_sha256="wrong")
            existing = root / "existing"
            existing.mkdir()
            (existing / "user_data.txt").write_text("Keep me")
            with self.assertRaises(FileExistsError):
                self.do_import(archive, existing)
            self.assertEqual((existing / "user_data.txt").read_text(), "Keep me")

    def test_rejects_bad_sensor_alignment_and_overlapping_annotations_without_publishing_partial_data(self):
        for options in ({"overlap": True}, {"truncate_gyro": True}):
            with self.subTest(options=options), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                archive = self.fixture(root, **options)
                with self.assertRaises(ValueError):
                    self.do_import(archive, root / "converted")
                self.assertFalse((root / "converted").exists())

    def test_activity_budget_caps_each_participant_activity_and_keeps_complete_sequences(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            manifest = self.do_import(self.fixture(root), root / "converted", max_windows_per_activity=20)
            self.assertEqual(manifest["total_windows"], 60)
            self.assertEqual(manifest["max_windows_per_activity_per_participant"], 20)
            self.assertEqual(manifest["windows_per_original_activity"], {"STANDING": 60})
        with self.assertRaises(ValueError):
            participant_splits([1, 2])


if __name__ == "__main__":
    unittest.main()
