"""Contracts for real phone-stream alignment, public provenance and held-out participants."""

import json
from pathlib import Path
import tempfile
import unittest
import zipfile

import numpy as np

from feature_engineering import load_jsonl_files, POSTURE_TO_INDEX
from import_public_motion import sha256_file
from import_wisdm_motion import ACTIVITIES, ARCHIVE_SHA256, DATASET_ID, SensorRun, import_wisdm, interpolate
from public_background import append_public_background, load_public_background
from deployment_quality import deployment_quality_issues, POSTURE_LABELS


class WisdmImportTest(unittest.TestCase):
    def fixture(self, root: Path):
        path = root / "wisdm.zip"
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("wisdm-dataset/README.txt", "Phone and watch sensor source; retain attribution.")
            archive.writestr("wisdm-dataset/activity_key.txt", "\n".join(f"{value} = {key}" for key, value in ACTIVITIES.items()))
            for subject in range(1600, 1603):
                for sensor, step in (("accel", 20_000_000), ("gyro", 50_000_000)):
                    rows = []
                    for activity, base in (("A", 1_000_000_000), ("E", 10_000_000_000)):
                        for index in range(0, 300 if sensor == "accel" else 120):
                            time = base + index * step + (10_000_000 if sensor == "gyro" else 0)
                            rows.append(f"{subject},{activity},{time},1,2,3;")
                    archive.writestr(f"wisdm-dataset/raw/phone/{sensor}/data_{subject}_{sensor}_phone.txt", "\n".join(rows))
                archive.writestr(f"wisdm-dataset/raw/watch/accel/data_{subject}_accel_watch.txt", "WATCH DATA MUST NEVER BE READ")
        return path

    def converted(self, root):
        archive = self.fixture(root)
        digest = sha256_file(archive)
        output = root / "converted"
        manifest = import_wisdm(archive, output, max_windows_per_activity=20, expected_sha256=digest)
        return output, manifest, digest

    def test_real_sensor_overlap_is_resampled_without_extrapolating_or_filling_dropouts(self):
        run = SensorRun("A", [0, 100_000_000], [[0, 0, 0], [10, 20, 30]])
        self.assertEqual(interpolate(run, 20_000_000), [2, 4, 6])
        self.assertEqual(interpolate(run, 100_000_000), [10, 20, 30])
        with self.assertRaises(ValueError):
            interpolate(run, -1)
        with self.assertRaises(ValueError):
            interpolate(SensorRun("A", [0, 500_000_000], [[0, 0, 0], [1, 1, 1]]), 250_000_000)

    def test_phone_only_import_keeps_every_participant_in_one_split_and_never_labels_standing_as_qiyam(self):
        with tempfile.TemporaryDirectory() as directory:
            output, manifest, digest = self.converted(Path(directory))
            self.assertEqual(manifest["total_windows"], 120)
            partitions, _ = load_public_background(output, training=False, expected_archive_sha256=digest)
            self.assertEqual(set(partitions), {"train", "val", "test"})
            self.assertTrue(all(len(rows) == 40 for rows in partitions.values()))
            seen = set()
            for split, rows in partitions.items():
                participants = {row["participant_id"] for row in rows}
                self.assertFalse(seen & participants)
                seen |= participants
                self.assertTrue(all(row["dataset_split"] == split and row["posture"] == "NOT_PRAYING" for row in rows))
                self.assertTrue(all(row["accel_x"] == [1.0] * 5 and row["gyro_z"] == [3.0] * 5 for row in rows))
                self.assertTrue(all(row["pose_training_eligible"] is False for row in rows if row["original_activity"] == "standing"))
            self.assertEqual(load_jsonl_files(str(output)), []) # No accidental mixing into the old trainer.

    def test_pose_training_excludes_ambiguous_static_activities_and_appends_without_reshuffling(self):
        with tempfile.TemporaryDirectory() as directory:
            output, _, digest = self.converted(Path(directory))
            partitions, _ = load_public_background(output, expected_archive_sha256=digest)
            self.assertTrue(all(len(rows) == 20 for rows in partitions.values()))
            self.assertTrue(all(row["original_activity"] == "walking" for rows in partitions.values() for row in rows))
            local = {split: (np.zeros((2, 20, 30), dtype=np.float32), np.array([0, 1])) for split in partitions}
            merged, samples, summary = append_public_background(local, output, expected_archive_sha256=digest)
            for x, y in merged.values():
                self.assertEqual(x.shape, (3, 20, 30))
                self.assertEqual(y.tolist(), [0, 1, POSTURE_TO_INDEX["NOT_PRAYING"]])
            self.assertEqual(len(samples), 60)
            self.assertEqual(summary["split_strategy"], "participant_isolated")

    def test_tampered_files_and_participant_partition_or_prayer_label_changes_are_rejected(self):
        for change in ("checksum", "partition", "label"):
            with self.subTest(change=change), tempfile.TemporaryDirectory() as directory:
                output, manifest, digest = self.converted(Path(directory))
                name = next(iter(manifest["files"]))
                file = output / name
                rows = [json.loads(line) for line in file.read_text().splitlines()]
                if change == "partition":
                    rows[0]["dataset_split"] = "val" if rows[0]["dataset_split"] != "val" else "train"
                else:
                    rows[0]["posture"] = "QIYAM"
                file.write_text("\n".join(json.dumps(row) for row in rows) + "\n")
                if change != "checksum":
                    manifest["files"][name] = {"bytes": file.stat().st_size, "sha256": sha256_file(file)}
                    (output / "public_dataset_manifest.json").write_text(json.dumps(manifest))
                with self.assertRaises(ValueError):
                    load_public_background(output, expected_archive_sha256=digest)

    def test_high_public_scores_cannot_hide_bad_local_prayer_detection_at_deployment(self):
        report = {"dataset": {"split_strategy": "session_isolated", "sequences": {"test": {label: 100 for label in POSTURE_LABELS}}},
            "metrics": {"test_accuracy": .99, "per_class_f1_test": {label: .99 for label in POSTURE_LABELS}},
            "public_sources": [{"dataset_id": DATASET_ID, "archive_sha256": ARCHIVE_SHA256,
                "license_status": "CC-BY-4.0", "split_strategy": "participant_isolated"}]}
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "report.json"
            path.write_text(json.dumps(report))
            self.assertTrue(any("local" in issue for issue in deployment_quality_issues(path)))
            report["metrics"].update({"local_test_accuracy": .95, "local_per_class_f1_test": {label: .8 for label in POSTURE_LABELS}})
            report["dataset"]["local_test_sequences"] = {label: 10 for label in POSTURE_LABELS}
            path.write_text(json.dumps(report))
            self.assertEqual(deployment_quality_issues(path), [])
            report["public_sources"][0]["license_status"] = "conflicting_terms_research_only"
            path.write_text(json.dumps(report))
            self.assertTrue(any("license" in issue for issue in deployment_quality_issues(path)))


if __name__ == "__main__":
    unittest.main()
