"""Curation must not invent prayer labels, overwrite raw data, or absorb public exports."""

import contextlib
import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import prepare_dataset


class DatasetPreparationTest(unittest.TestCase):
    def test_reviewed_claimed_prayers_without_any_sujud_are_flagged_but_manual_and_negative_takes_are_not(self):
        row = {"collection_mode": "live", "human_reviewed": True, "target_rakah_count": 2, "posture": "QIYAM"}
        self.assertTrue(prepare_dataset.recording_quality_issues([row]))
        self.assertEqual(prepare_dataset.recording_quality_issues([row, {**row, "posture": "SUJUD"}]), [])
        self.assertEqual(prepare_dataset.recording_quality_issues([{**row, "collection_mode": "manual"}]), [])
        self.assertEqual(prepare_dataset.recording_quality_issues([{**row, "target_rakah_count": 0, "posture": "NOT_PRAYING"}]), [])
        self.assertTrue(prepare_dataset.recording_quality_issues([{"collection_mode": "public_dataset"}]))

    def test_new_experiment_preserves_raw_and_previous_training_files_and_excludes_public_data(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            raw = root / "data"
            raw.mkdir()
            old = raw / "train_ready"
            old.mkdir()
            (old / "user_owned.jsonl").write_text("keep existing training data")
            public = raw / "public" / "source"
            public.mkdir(parents=True)
            (public / "public.jsonl").write_text(json.dumps({"collection_mode": "public_dataset"}) + "\n")
            recording = raw / "salah_data_20261209_000000_manual01.jsonl"
            original = json.dumps({"posture": "QIYAM", "session_id": "manual01", "timestamp": 1000,
                                   "collection_mode": "manual", "schema_version": 2}) + "\n"
            recording.write_text(original)
            output = root / "experiment"
            with patch.multiple(prepare_dataset, DATA_ROOT=raw, OUTPUT_DIR=old, _output_dir_cleaned=False):
                with contextlib.redirect_stdout(io.StringIO()):
                    prepare_dataset.main(False, output)
                with self.assertRaises(FileExistsError):
                    prepare_dataset.main(False, output)
            self.assertEqual(recording.read_text(), original)
            self.assertEqual((old / "user_owned.jsonl").read_text(), "keep existing training data")
            files = list(output.glob("*.jsonl"))
            self.assertEqual(len(files), 1)
            self.assertEqual(json.loads(files[0].read_text())["posture"], "QIYAM")


if __name__ == "__main__":
    unittest.main()
