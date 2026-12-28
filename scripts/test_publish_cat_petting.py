import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError

import publish_cat_petting as cat
from generate_manifest import get_category, get_cdn_key


class CatPublisherTest(unittest.TestCase):
    def setUp(self):
        self.payload = cat.MODEL.read_bytes()
        self.manifest = {
            "base_url": cat.CDN, "version": 55, "total_files": 1, "total_size": 10,
            "assets": {"live-only": {"category": "other", "size": 10}},
            "categories": {"other": {"total_size": 10, "file_count": 1}},
        }

    def test_manifest_generator_keeps_model_path(self):
        self.assertEqual(get_cdn_key(cat.KEY), cat.KEY)
        self.assertEqual(get_category(cat.KEY), cat.CATEGORY)
        self.assertEqual(get_cdn_key("content.json"), "json/content.json")

    def test_catalog_is_additive_and_repeatable(self):
        self.assertTrue(cat.add_model(self.manifest, self.payload))
        self.assertFalse(cat.add_model(self.manifest, self.payload))
        self.assertEqual(self.manifest["version"], 56)
        self.assertEqual(self.manifest["total_files"], 2)
        self.assertEqual(self.manifest["total_size"], 10 + len(self.payload))
        self.assertFalse(self.manifest["categories"][cat.CATEGORY]["required"])
        self.assertFalse(self.manifest["assets"][cat.KEY]["required"])
        with self.assertRaises(ValueError):
            cat.add_model(self.manifest, self.payload + b" ")

    def test_bad_weights_rejected_before_catalog_changes(self):
        for values in ([0] * 30, [0] * 30 + [float("inf")], [0] * 30 + ["bad"]):
            with self.assertRaises(ValueError):
                cat.add_model(self.manifest, json.dumps({"cat_petting_v1": values}).encode())
        self.assertEqual(list(self.manifest["assets"]), ["live-only"])

    def test_offline_weights_match_published_payload(self):
        source = (cat.PROJECT_DIR / "core/components/src/commonMain/kotlin/com/starception/"
                  "submission/feature/prayertimes/PettingWeights.kt").read_text()
        self.assertIn('"""' + self.payload.decode().strip() + '"""', source)

    def test_publish_uses_live_etag_and_verifies_model_before_catalog(self):
        origin = io.BytesIO(json.dumps(self.manifest).encode())
        origin.headers = {"ETag": '"current"'}
        cat.add_model(self.manifest, self.payload)
        public = io.BytesIO(json.dumps(self.manifest).encode())
        with tempfile.TemporaryDirectory() as tmp, patch.object(cat, "urlopen") as request:
            local = Path(tmp) / "manifest.json"
            local.write_bytes(cat.MANIFEST_FILE.read_bytes())
            request.side_effect = [origin, io.BytesIO(), io.BytesIO(self.payload), io.BytesIO(), public]
            with patch.object(cat, "MANIFEST_FILE", local), patch.object(cat, "ASSETS_DIR", Path(tmp)):
                cat.publish(self.payload)
            get, create, verify, update, check = [call.args[0] for call in request.call_args_list]
            self.assertEqual(get.method, "GET")
            self.assertEqual(create.get_header("If-none-match"), "*")
            self.assertEqual(verify, f"{cat.CDN}/{cat.KEY}")
            self.assertEqual(update.get_header("If-match"), '"current"')
            self.assertEqual(json.loads(update.data), self.manifest)
            self.assertEqual(check, f"{cat.CDN}/manifest.json")

    def test_conflicting_object_stops_publication(self):
        origin = io.BytesIO(json.dumps(self.manifest).encode())
        origin.headers = {"ETag": '"current"'}
        conflict = HTTPError(cat.KEY, 412, "Already exists", {}, None)
        with patch.object(cat, "urlopen", side_effect=[origin, conflict, io.BytesIO(b"different")]) as request:
            with self.assertRaises(ValueError):
                cat.publish(self.payload)
            self.assertEqual(request.call_count, 3)


if __name__ == "__main__":
    unittest.main()
