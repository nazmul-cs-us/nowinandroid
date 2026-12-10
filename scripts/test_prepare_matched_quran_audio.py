import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch
import urllib.error
import threading

import prepare_matched_quran_audio as bundle


class MatchedQuranPreparationTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.prefix = "audio/quran/matched/test-release"

    def metadata(self, surah=1):
        return {"audio_files": [{
            "id": 900 + surah, "chapter_id": surah, "audio_url": bundle.audio_url(surah),
            "duration": 4000, "file_size": 999999,
            "verse_timings": [
                {"verse_key": f"{surah}:1", "timestamp_from": 0, "timestamp_to": 2000},
                {"verse_key": f"{surah}:2", "timestamp_from": 2000, "timestamp_to": 4000},
            ],
        }]}

    def raw(self, document=None):
        return json.dumps(document or self.metadata()).encode()

    def download(self, url, destination):
        self.assertEqual(bundle.audio_url(1), url)
        destination.write_bytes(b"exact paired recording")

    def stage(self, **kwargs):
        return bundle.prepare_track(self.root, self.prefix, 1, 2, self.raw(), **kwargs)

    def test_metadata_only_never_downloads_or_becomes_publishable(self):
        result = self.stage()
        self.assertEqual("metadata_checked", result["status"])
        self.assertFalse((self.root / "001.mp3").exists())
        self.assertEqual(self.raw(), (self.root / "001.provider.json").read_bytes())
        self.assertFalse(bundle.complete_tracks([result]))

    def test_actual_transfer_and_unchanged_provider_metadata_are_bound_together(self):
        result = self.stage(fetch_audio=self.download, probe=lambda _: 4000)
        self.assertEqual("integrity_checked", result["status"])
        sidecar = json.loads((self.root / "001.json").read_text())
        self.assertEqual(len(b"exact paired recording"), sidecar["audio"]["bytes"])
        self.assertEqual(bundle.sha256(self.root / "001.mp3"), sidecar["audio"]["sha256"])
        self.assertEqual(bundle.sha256(self.root / "001.provider.json"), sidecar["provider_sha256"])
        self.assertEqual(self.raw(), (self.root / "001.provider.json").read_bytes())

    def test_wrong_recording_missing_ayahs_overlaps_and_duration_mismatch_are_rejected(self):
        for defect in ("chapter", "url", "missing", "overlap", "duration"):
            with self.subTest(defect=defect), tempfile.TemporaryDirectory() as directory:
                document = self.metadata()
                audio = document["audio_files"][0]
                if defect == "chapter": audio["chapter_id"] = 2
                if defect == "url": audio["audio_url"] = "https://example.org/audio.mp3"
                if defect == "missing": audio["verse_timings"].pop()
                if defect == "overlap": audio["verse_timings"][1]["timestamp_from"] = 1900
                if defect == "duration": audio["duration"] = 20000
                result = bundle.prepare_track(Path(directory), self.prefix, 1, 2, self.raw(document),
                    fetch_audio=lambda *_: self.fail("Bad metadata must not trigger an audio transfer"))
                self.assertEqual("blocked", result["status"])
                self.assertFalse((Path(directory) / "001.json").exists())

    def test_other_qdc_variants_use_their_own_inventory_url_and_recording_id(self):
        document = self.metadata()
        source = document["audio_files"][0]
        source["audio_url"] = "https://download.quranicaudio.com/quran/yasser//001.mp3"
        inventory = {1: {"id": source["id"], "audio_url": source["audio_url"]}}
        result = bundle.prepare_track(self.root, self.prefix, 1, 2, self.raw(document), reciter=97,
            inventory=inventory, fetch_audio=lambda url, path: path.write_bytes(b"Yasser test fixture"),
            probe=lambda _: 4000)
        self.assertEqual("integrity_checked", result["status"])
        saved = json.loads((self.root / "001.json").read_text())
        self.assertEqual(97, saved["reciter"])
        self.assertIn("/reciters/97/", saved["provider_url"])
        inventory[1]["id"] = 123456
        with self.assertRaisesRegex(ValueError, "different recordings"):
            bundle.validate_metadata(document, 1, 2, 97, inventory)

    def test_unassigned_provider_inventory_rows_do_not_inflate_surah_coverage(self):
        inventory = [{"id": n, "chapter_id": n, "audio_url": f"https://download.quranicaudio.com/{n}.mp3"}
                     for n in range(1, 115)]
        inventory.append({"id": 12156, "chapter_id": None, "audio_url": None})
        bundle.write_json(self.root / "inventory.json", {"audio_files": inventory})
        self.assertEqual(set(range(1, 115)), set(bundle.load_inventory(self.root, 3, fetch=False)))

    def test_partial_publication_is_explicit_and_cannot_claim_complete_quran_coverage(self):
        bundle.write_json(self.root / "index.json", {"schema": bundle.SCHEMA, "release": "test-release",
            "reciter": 7, "prefix": self.prefix, "complete": False, "tracks": []})
        with self.assertRaisesRegex(ValueError, "every surah"):
            bundle.verify_bundle(self.root, allow_partial=True)
        changed = json.loads((self.root / "index.json").read_text())
        changed["complete"] = True
        bundle.write_json(self.root / "index.json", changed)
        with self.assertRaisesRegex(ValueError, "inconsistent"):
            bundle.verify_bundle(self.root, allow_partial=True)

    def test_nan_or_fractional_provider_values_are_not_accepted(self):
        for value in (float("nan"), float("inf"), True, -1, 1.2, "4000"):
            document = self.metadata()
            document["audio_files"][0]["duration"] = value
            with self.subTest(value=value), self.assertRaises(ValueError):
                bundle.validate_metadata(document, 1, 2)

    def test_an_audio_duration_mismatch_does_not_commit_a_pair(self):
        result = self.stage(fetch_audio=self.download, probe=lambda _: 20000)
        self.assertEqual("blocked", result["status"])
        self.assertFalse((self.root / "001.json").exists())
        self.assertFalse((self.root / "001.mp3").exists())
        self.assertEqual([], list(self.root.glob("*.part")))

    def test_resume_reuses_only_digest_checked_audio(self):
        self.stage(fetch_audio=self.download, probe=lambda _: 4000)
        result = self.stage(fetch_audio=lambda *_: self.fail("Must reuse the checked pair"), probe=lambda _: 4000)
        self.assertEqual("integrity_checked", result["status"])
        original = self.root / "001.mp3"
        original.write_bytes(b"corruption, kept for inspection")
        result = self.stage(fetch_audio=lambda *_: self.fail("Must not overwrite unknown audio"), probe=lambda _: 4000)
        self.assertEqual("blocked", result["status"])
        self.assertEqual(b"corruption, kept for inspection", original.read_bytes())

    def test_metadata_audit_does_not_downgrade_an_already_checked_pair(self):
        self.stage(fetch_audio=self.download, probe=lambda _: 4000)
        self.assertEqual("integrity_checked", self.stage()["status"])

    def test_batch_publication_stops_before_staging_when_login_is_missing(self):
        args = SimpleNamespace(confirm_redistribution_rights=True)
        with patch.object(bundle.subprocess, "run", return_value=SimpleNamespace(returncode=1)), \
                patch.object(bundle, "prepare") as prepare, patch.object(bundle, "read_url") as fetch:
            with self.assertRaisesRegex(ValueError, "not authenticated"):
                bundle.publish_all(args)
        prepare.assert_not_called()
        fetch.assert_not_called()

    def test_changed_snapshots_are_not_overwritten(self):
        self.stage()
        changed = self.metadata()
        changed["audio_files"][0]["id"] = 2222
        result = bundle.prepare_track(self.root, self.prefix, 1, 2, self.raw(changed))
        self.assertEqual("blocked", result["status"])
        self.assertEqual(self.raw(), (self.root / "001.provider.json").read_bytes())

    def test_failed_transfers_clean_up_only_their_own_partial_file(self):
        def interrupted(url, path):
            path.write_bytes(b"partial")
            raise OSError("Disconnected")
        result = self.stage(fetch_audio=interrupted)
        self.assertEqual("blocked", result["status"])
        self.assertFalse((self.root / "001.mp3").exists())
        self.assertEqual([], list(self.root.glob("*.part")))
        self.assertTrue((self.root / "001.provider.json").exists())

    def test_completeness_requires_114_unique_integrity_checked_pairs(self):
        rows = [{"surah": n, "status": "integrity_checked"} for n in range(1, 115)]
        self.assertTrue(bundle.complete_tracks(rows))
        self.assertFalse(bundle.complete_tracks(rows[:-1]))
        rows[-1] = rows[0]
        self.assertFalse(bundle.complete_tracks(rows))
        rows[-1] = {"surah": 114, "status": "metadata_checked"}
        self.assertFalse(bundle.complete_tracks(rows))

    def test_publishing_requires_rights_confirmation_before_any_commands(self):
        with patch.object(bundle.subprocess, "run") as run:
            with self.assertRaisesRegex(ValueError, "redistribute"):
                bundle.publish(self.root)
            run.assert_not_called()

    def test_full_bundle_verification_binds_every_member_and_rejects_legacy_keys(self):
        rows = []
        for surah in range(1, 115):
            result = bundle.prepare_track(self.root, self.prefix, surah, 2, self.raw(self.metadata(surah)),
                fetch_audio=lambda url, path: path.write_bytes(b"paired recording"), probe=lambda _: 4000)
            self.assertEqual("integrity_checked", result["status"])
            rows.append(result)
        bundle.write_json(self.root / "chapters.json", {
            "chapters": [{"id": n, "verses_count": 2} for n in range(1, 115)]})
        bundle.write_json(self.root / "index.json", {"schema": bundle.SCHEMA, "release": "test-release",
            "reciter": 7, "prefix": self.prefix, "complete": True, "tracks": rows})
        with patch.object(bundle, "probe_duration", return_value=4000):
            index, objects = bundle.verify_bundle(self.root)
            self.assertTrue(index["complete"])
            self.assertEqual(342, len(objects))
            self.assertTrue(all(key.startswith(self.prefix + "/") for key, _, _ in objects))
            path = self.root / "002.json"
            changed = json.loads(path.read_text())
            changed["audio"]["key"] = "audio/quran/arabic/002-al-baqarah.ogg"
            bundle.write_json(path, changed)
            with self.assertRaisesRegex(ValueError, "identity"):
                bundle.verify_bundle(self.root)

    def test_incomplete_bundle_is_blocked_even_with_a_confirmed_license(self):
        bundle.write_json(self.root / "index.json", {"schema": bundle.SCHEMA, "release": "test-release",
            "reciter": 7, "prefix": self.prefix, "complete": False, "tracks": []})
        with patch.object(bundle.subprocess, "run") as run:
            with self.assertRaisesRegex(ValueError, "incomplete"):
                bundle.publish(self.root, rights_confirmed=True)
            run.assert_not_called()

    def test_activation_requires_an_acknowledged_readback_verified_publication(self):
        bundle.write_json(self.root / "catalog.provider.json", {"reciters": [{"id": 7, "name": "Alafasy"}]})
        with self.assertRaisesRegex(ValueError, "No acknowledged"):
            bundle.activation_catalog(self.root, expected_variants=1)

    def test_activation_binds_the_published_audio_and_provider_json_digests(self):
        bundle.write_json(self.root / "catalog.provider.json", {"reciters": [{"id": 7, "name": "Alafasy"}]})
        directory = self.root / "qdc-7"
        directory.mkdir()
        row = bundle.prepare_track(directory, self.prefix, 1, 2, self.raw(),
            fetch_audio=self.download, probe=lambda _: 4000)
        index = {"schema": bundle.SCHEMA, "reciter": 7, "prefix": self.prefix, "tracks": [row]}
        raw_index = json.dumps(index).encode()
        index_url = bundle.CDN + "/" + self.prefix + "/index.json"
        bundle.write_json(directory / "published.json", {"reciter": 7, "index_url": index_url,
            "index_sha256": bundle.hashlib.sha256(raw_index).hexdigest()})
        bundle.write_json(directory / "chapters.json", {"chapters": [{"id": 1, "verses_count": 2}]})
        def read(url, **kwargs):
            if url == index_url: return raw_index
            if url.endswith("001.provider.json"): return (directory / "001.provider.json").read_bytes()
            if url.endswith("001.json"): return (directory / "001.json").read_bytes()
            self.fail("Activation must not download or rewrite audio")
        with patch.object(bundle, "read_url", side_effect=read):
            activation = bundle.activation_catalog(self.root, expected_variants=1)
        track = activation["reciters"][0]["tracks"]["1"]
        self.assertEqual(bundle.sha256(directory / "001.provider.json"), track["provider_sha256"])
        self.assertEqual(bundle.sha256(directory / "001.mp3"), track["audio_sha256"])
        self.assertFalse(activation["reciters"][0]["complete"])
        self.assertIn(2, activation["reciters"][0]["withheld_surahs"])

    def fake_publish_inputs(self):
        audio = self.root / "001.mp3"
        audio.write_bytes(b"paired bytes")
        (self.root / "index.json").write_text("{}")
        return ({"prefix": self.prefix}, [(self.prefix + "/001.mp3", audio, "audio/mpeg")])

    def missing(self, url):
        return urllib.error.HTTPError(url, 404, "not found", None, None)

    def test_publication_uses_remote_asset_bucket_and_writes_index_last(self):
        inputs = self.fake_publish_inputs()
        calls = {}
        def read(url, **kwargs):
            calls[url] = calls.get(url, 0) + 1
            if url.endswith("index.json") or calls[url] == 1:
                raise self.missing(url)
            return b"paired bytes"
        with patch.object(bundle, "verify_bundle", return_value=inputs), \
                patch.object(bundle, "read_url", side_effect=read), \
                patch.object(bundle.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as run, \
                patch("builtins.print"):
            bundle.publish(self.root, rights_confirmed=True)
        puts = [call.args[0] for call in run.call_args_list if "put" in call.args[0]]
        self.assertEqual(2, len(puts))
        self.assertTrue(puts[-1][4].endswith("/index.json"))
        for command in puts:
            self.assertIn("--remote", command)
            self.assertTrue(command[4].startswith("starception-assets/audio/quran/matched/"))
            self.assertFalse(any("starception-userdata" in part or "manifest.json" in part for part in command))
        self.assertTrue(all(call.kwargs["env"]["CLOUDFLARE_ACCOUNT_ID"] == bundle.ACCOUNT_ID
                            for call in run.call_args_list))

    def test_a_different_existing_object_is_not_overwritten(self):
        inputs = self.fake_publish_inputs()
        def read(url, **kwargs):
            if url.endswith("index.json"): raise self.missing(url)
            return b"different published recording"
        with patch.object(bundle, "verify_bundle", return_value=inputs), \
                patch.object(bundle, "read_url", side_effect=read), \
                patch.object(bundle.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as run:
            with self.assertRaisesRegex(ValueError, "immutable"):
                bundle.publish(self.root, rights_confirmed=True)
        self.assertEqual(1, run.call_count)  # whoami only; no writes

    def test_parallel_uploads_are_all_readback_checked_before_index_publication(self):
        paths = []
        for i in range(6):
            path = self.root / f"object-{i}.json"
            path.write_text(f"object {i}")
            paths.append((f"{self.prefix}/{path.name}", path, "application/json"))
        (self.root / "index.json").write_text("{}")
        remote = {}
        readback = set()
        lock = threading.Lock()
        def read(url, **kwargs):
            key = url.removeprefix(bundle.CDN + "/")
            with lock:
                if key not in remote: raise self.missing(url)
                readback.add(key)
                return remote[key]
        def run(command, **kwargs):
            if command[1] == "whoami": return SimpleNamespace(returncode=0)
            key = command[4].removeprefix(bundle.BUCKET + "/")
            path = Path(next(part.removeprefix("--file=") for part in command if part.startswith("--file=")))
            with lock:
                if key.endswith("index.json"):
                    self.assertEqual({item[0] for item in paths}, readback)
                remote[key] = path.read_bytes()
            return SimpleNamespace(returncode=0)
        with patch.object(bundle, "verify_bundle", return_value=({"prefix": self.prefix}, paths)), \
                patch.object(bundle, "read_url", side_effect=read), \
                patch.object(bundle.subprocess, "run", side_effect=run), patch("builtins.print"):
            bundle.publish(self.root, rights_confirmed=True, upload_workers=4)
        self.assertIn(f"{self.prefix}/index.json", remote)

    def test_an_interrupted_publish_acknowledgement_is_verified_without_repeating_writes(self):
        inputs = self.fake_publish_inputs()
        def read(url, **kwargs):
            return b"{}" if url.endswith("index.json") else b"paired bytes"
        with patch.object(bundle, "verify_bundle", return_value=inputs), \
                patch.object(bundle, "read_url", side_effect=read), \
                patch.object(bundle.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as run, \
                patch("builtins.print"):
            bundle.publish(self.root, rights_confirmed=True)
        self.assertEqual(1, run.call_count)
        self.assertEqual(["wrangler", "whoami"], run.call_args.args[0])

    def test_bad_public_readback_never_activates_the_index(self):
        inputs = self.fake_publish_inputs()
        calls = {}
        def read(url, **kwargs):
            calls[url] = calls.get(url, 0) + 1
            if url.endswith("index.json") or calls[url] == 1: raise self.missing(url)
            return b"corrupt public transfer"
        with patch.object(bundle, "verify_bundle", return_value=inputs), \
                patch.object(bundle, "read_url", side_effect=read), \
                patch.object(bundle.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as run:
            with self.assertRaisesRegex(ValueError, "readback"):
                bundle.publish(self.root, rights_confirmed=True)
        puts = [call.args[0] for call in run.call_args_list if "put" in call.args[0]]
        self.assertEqual(1, len(puts))
        self.assertFalse(puts[0][4].endswith("/index.json"))


if __name__ == "__main__":
    unittest.main()
