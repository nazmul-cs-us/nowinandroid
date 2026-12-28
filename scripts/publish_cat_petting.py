"""Add the optional petting classifier to the live R2 catalog. Dry run unless --publish."""

import argparse
import hashlib
import json
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import urlopen

from s3_upload import ASSETS_DIR, MANIFEST_FILE, PROJECT_DIR, signed_request

KEY = "models/cat_petting/cat-petting-v1.json"
CATEGORY = "model_cat_petting"
MODEL = PROJECT_DIR / "training/cat_petting" / Path(KEY).name
CDN = "https://pub-aeff8de563e549db8ec4ee32f72790e4.r2.dev"


def add_model(manifest, payload):
    model = json.loads(payload)
    weights = model.get("cat_petting_v1")
    if (len(payload) > 2048 or len(model) != 1 or not isinstance(weights, list) or
            len(weights) != 31 or any(type(x) not in (int, float) or not -100 <= x <= 100 for x in weights)):
        raise ValueError("Invalid cat petting model")
    if manifest["base_url"].rstrip("/") != CDN:
        raise ValueError("Unexpected CDN origin")
    assets, categories = manifest["assets"], manifest["categories"]
    entry = dict(size=len(payload), sha256=hashlib.sha256(payload).hexdigest(), category=CATEGORY, required=False)
    summary = dict(total_size=len(payload), file_count=1, required=False)
    if KEY in assets or CATEGORY in categories:
        if assets.get(KEY) == entry and categories.get(CATEGORY) == summary:
            return False
        raise ValueError("Conflicting model release. Refusing to overwrite it.")
    assets[KEY] = entry
    categories[CATEGORY] = summary
    manifest["total_size"] += len(payload)
    manifest["total_files"] += 1
    manifest["version"] += 1
    return True


def publish(payload):
    # Read from the origin, never from the local snapshot or the public cache.
    with urlopen(signed_request("manifest.json"), timeout=30) as response:
        etag = response.headers["ETag"]
        manifest = json.load(response)
    if not etag or etag.startswith("W/"):
        raise ValueError("Missing strong ETag on the live manifest")
    changed = add_model(manifest, payload)
    try:
        with urlopen(signed_request(KEY, payload, "application/json", create=True), timeout=30):
            pass
    except HTTPError as error:
        if error.code != 412:
            raise
        # Retry after an interrupted publish. Only reuse a byte-identical artifact.
        with urlopen(signed_request(KEY), timeout=30) as response:
            if response.read() != payload:
                raise ValueError("A different model already exists at this key") from error

    with urlopen(f"{CDN}/{KEY}", timeout=30) as response:
        if response.read() != payload:
            raise ValueError("Public model verification failed")
    if changed:
        body = json.dumps(manifest, indent=2).encode()
        with urlopen(signed_request("manifest.json", body, "application/json", if_match=etag), timeout=30):
            pass
    with urlopen(f"{CDN}/manifest.json", timeout=30) as response:
        public = json.load(response)
    if (public["assets"].get(KEY) != manifest["assets"][KEY] or
            public["categories"].get(CATEGORY) != manifest["categories"][CATEGORY]):
        raise ValueError("Public catalog not yet verified. Retry after CDN refresh.")
    for path in (MANIFEST_FILE, ASSETS_DIR / "manifest.json"):
        original = path.read_text()
        local = json.loads(original)
        if add_model(local, payload):
            path.write_text(json.dumps(local, indent=2) + ("\n" if original.endswith("\n") else ""))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--publish", action="store_true")
    args = parser.parse_args()
    data = MODEL.read_bytes()
    if args.publish:
        try:
            publish(data)
            print("Verified public model and catalog:", f"{CDN}/{KEY}")
        except (URLError, ValueError, OSError) as error:
            raise SystemExit(f"Publication could not be verified: {error}")
    else:
        snapshot = json.loads(MANIFEST_FILE.read_bytes())
        add_model(snapshot, data)
        print("Dry run:", KEY, snapshot["assets"][KEY], "total files:", snapshot["total_files"])
