#!/usr/bin/env python3
"""Stage exact Alafasy QDC recordings and timestamps; never replace legacy audio.

Preparation is local. Publishing is a separate, rights-confirmed Wrangler command,
requires explicit partial-coverage consent, verifies public readback, and publishes the index last.
The global CDN manifest and the private settings Worker are never modified.
"""

import argparse
import concurrent.futures
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from types import SimpleNamespace


SCHEMA = "starception.matched-recitation.v1"
RECITER = 7
BUCKET = "starception-assets"
ACCOUNT_ID = "a535d591f409b4a31c39625dc1ffd6c7"
CDN = "https://pub-aeff8de563e549db8ec4ee32f72790e4.r2.dev"
MAX_AUDIO_BYTES = 256 * 1024 * 1024
CHAPTERS_URL = "https://api.quran.com/api/v4/chapters"
CATALOG_URL = "https://api.qurancdn.com/api/qdc/audio/reciters"
REQUEST_HEADERS = {"Accept-Encoding": "identity", "User-Agent": "StarceptionRecitationAudit/1.0"}


def sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(64 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def metadata_url(surah, reciter=RECITER):
    return f"{CATALOG_URL}/{reciter}/audio_files?chapter={surah}&segments=true"


def audio_url(surah):
    return f"https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/{surah}.mp3"


def read_url(url, limit=16 * 1024 * 1024):
    request = urllib.request.Request(url, headers=REQUEST_HEADERS)
    with urllib.request.urlopen(request, timeout=45) as response:
        if response.status != 200 or not response.url.startswith("https://"):
            raise ValueError("Unexpected HTTP response")
        data = response.read(limit + 1)
        if len(data) > limit:
            raise ValueError("Metadata exceeded the size limit")
        return data


def save_snapshot(path, data):
    """A release's provider snapshot is immutable, including on resume."""
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        if path.read_bytes() != data:
            raise ValueError(f"Snapshot changed: {path.name}; use a new release directory")
        return
    with path.open("xb") as stream:
        stream.write(data)


def write_json(path, value):
    path = Path(path)
    with tempfile.NamedTemporaryFile(dir=path.parent, suffix=".part", delete=False) as stream:
        temporary = Path(stream.name)
        try:
            stream.write((json.dumps(value, indent=2, ensure_ascii=False) + "\n").encode())
            stream.flush()
            os.fsync(stream.fileno())
        except BaseException:
            temporary.unlink(missing_ok=True)
            raise
    try:
        os.replace(temporary, path)
    finally:
        temporary.unlink(missing_ok=True)


def positive_integer(value, label):
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        raise ValueError(f"Invalid {label}")
    number = int(value)
    if number <= 0 or number != value:
        raise ValueError(f"Invalid {label}")
    return number


def validate_metadata(document, surah, expected_ayahs, reciter=RECITER, inventory=None):
    files = document.get("audio_files", [])
    if len(files) != 1:
        raise ValueError("Expected exactly one full-surah recording")
    source = files[0]
    expected_url = inventory[surah]["audio_url"] if inventory else (audio_url(surah) if reciter == RECITER else None)
    if expected_url is None:
        raise ValueError("This recording needs an explicit provider audio inventory")
    parsed_url = urllib.parse.urlsplit(expected_url)
    if (parsed_url.scheme != "https" or parsed_url.hostname != "download.quranicaudio.com" or
            parsed_url.username or parsed_url.password or parsed_url.port is not None or
            not parsed_url.path.endswith(".mp3")):
        raise ValueError("Unexpected provider audio host or format")
    if source.get("chapter_id") != surah or source.get("audio_url") != expected_url:
        raise ValueError("Unexpected chapter or recording URL")
    if inventory and source.get("id") != inventory[surah]["id"]:
        raise ValueError("Provider inventory and timing response identify different recordings")
    positive_integer(source.get("id"), "recording ID")
    duration = positive_integer(source.get("duration"), "provider duration")
    timings = source.get("verse_timings", [])
    if [row.get("verse_key") for row in timings] != [f"{surah}:{n}" for n in range(1, expected_ayahs + 1)]:
        raise ValueError("Missing, duplicate, or unordered ayah timestamps")
    for row in timings:
        start, end = row.get("timestamp_from"), row.get("timestamp_to")
        if type(start) is not int or type(end) is not int or start < 0 or end <= start:
            raise ValueError("Invalid ayah timestamp interval")
    for first, second in zip(timings, timings[1:]):
        if first["timestamp_to"] > second["timestamp_from"]:
            raise ValueError(f"Overlapping timestamps: {first['verse_key']} and {second['verse_key']}")
    validate_duration(timings, duration, "provider")
    return source


def validate_duration(timings, duration_ms, label):
    if duration_ms <= 0 or abs(timings[-1]["timestamp_to"] - duration_ms) > max(1500, duration_ms / 100):
        raise ValueError(f"{label} duration {duration_ms} ms does not match the final ayah end "
                         f"{timings[-1]['timestamp_to']} ms")


def download_audio(url, destination):
    request = urllib.request.Request(url, headers=REQUEST_HEADERS)
    with urllib.request.urlopen(request, timeout=60) as response:
        if response.status != 200 or response.url != url:
            raise ValueError("Unexpected audio response or redirect")
        length = int(response.headers.get("Content-Length", "0"))
        if length > MAX_AUDIO_BYTES:
            raise ValueError("Audio exceeds the size limit")
        copied = 0
        with Path(destination).open("wb") as stream:
            while chunk := response.read(64 * 1024):
                copied += len(chunk)
                if copied > MAX_AUDIO_BYTES:
                    raise ValueError("Audio exceeds the size limit")
                stream.write(chunk)
            stream.flush()
            os.fsync(stream.fileno())
        if copied == 0 or (length > 0 and copied != length):
            raise ValueError("Incomplete audio transfer")


def probe_duration(path):
    result = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "format=duration,format_name", "-of", "json", str(path)],
        check=True, capture_output=True, text=True, timeout=60,
    )
    media = json.loads(result.stdout)["format"]
    if media.get("format_name") != "mp3":
        raise ValueError("The source is not an MP3 recording")
    duration = float(media["duration"])
    if not math.isfinite(duration) or duration <= 0:
        raise ValueError("Invalid measured audio duration")
    return round(duration * 1000)


def prepare_track(root, prefix, surah, expected, metadata, fetch_audio=None, probe=None,
                  reciter=RECITER, inventory=None):
    """Metadata-only is the default. Failed checks never publish an audio pair."""
    root = Path(root)
    number = f"{surah:03d}"
    provider = root / f"{number}.provider.json"
    sidecar = root / f"{number}.json"
    audio = root / f"{number}.mp3"
    result = {"surah": surah, "status": "blocked", "errors": []}
    try:
        save_snapshot(provider, metadata)
        source = validate_metadata(json.loads(metadata), surah, expected, reciter, inventory)
        result.update(recording_id=source["id"], expected_ayahs=expected)
        if fetch_audio is None and not sidecar.exists():
            result["status"] = "metadata_checked"
            return result
        if sidecar.exists():
            saved = json.loads(sidecar.read_text())
            if (saved.get("schema") != SCHEMA or saved.get("surah") != surah or
                    saved.get("reciter") != reciter or saved.get("recording_id") != source["id"] or
                    saved.get("provider_sha256") != sha256(provider)):
                raise ValueError("Existing pair belongs to a different source")
            if not audio.is_file() or audio.stat().st_size != saved["audio"]["bytes"] or sha256(audio) != saved["audio"]["sha256"]:
                raise ValueError("Existing audio failed integrity checks; preserve it and use a new release directory")
        else:
            if audio.exists():
                raise ValueError("Audio without a verified sidecar already exists; it will not be overwritten")
            fd, name = tempfile.mkstemp(dir=root, prefix=f"{number}-", suffix=".part")
            os.close(fd)
            temporary = Path(name)
            try:
                fetch_audio(source["audio_url"], temporary)
                if not 0 < temporary.stat().st_size <= MAX_AUDIO_BYTES:
                    raise ValueError("Empty or oversized audio transfer")
                measured = (probe or probe_duration)(temporary)
                validate_duration(source["verse_timings"], measured, "measured audio")
                saved = {
                    "schema": SCHEMA, "surah": surah, "reciter": reciter,
                    "recording_id": source["id"], "expected_ayahs": expected,
                    "provider_url": metadata_url(surah, reciter), "provider_sha256": sha256(provider),
                    "provider_key": f"{prefix}/{provider.name}",
                    "audio": {"key": f"{prefix}/{audio.name}", "bytes": temporary.stat().st_size,
                              "sha256": sha256(temporary), "duration_ms": measured},
                }
                temporary.rename(audio)
                write_json(sidecar, saved)
            finally:
                temporary.unlink(missing_ok=True)
        # Re-probe resumed audio, rather than trusting a stored duration claim.
        measured = saved["audio"]["duration_ms"] if fetch_audio is None and probe is None else (probe or probe_duration)(audio)
        validate_duration(source["verse_timings"], measured, "measured audio")
        result.update(status="integrity_checked", audio_key=saved["audio"]["key"],
                      metadata_key=f"{prefix}/{sidecar.name}", audio_bytes=saved["audio"]["bytes"])
    except (ValueError, OSError, KeyError, TypeError, subprocess.SubprocessError) as error:
        result["errors"].append(str(error))
    return result


def complete_tracks(rows):
    return (len(rows) == 114 and {row["surah"] for row in rows} == set(range(1, 115)) and
            all(row["status"] == "integrity_checked" for row in rows))


def verify_bundle(root, allow_partial=False):
    root = Path(root)
    index = json.loads((root / "index.json").read_text())
    release = index.get("release", "")
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,79}", release):
        raise ValueError("Invalid release identity")
    prefix = f"audio/quran/matched/{release}"
    reciter = positive_integer(index.get("reciter"), "QDC recording ID")
    if index.get("schema") != SCHEMA or index.get("prefix") != prefix:
        raise ValueError("Unexpected bundle identity")
    rows = index.get("tracks", [])
    if bool(index.get("complete")) != complete_tracks(rows):
        raise ValueError("The bundle's completeness claim is inconsistent")
    if not index.get("complete") and not allow_partial:
        raise ValueError("Publishing requires all 114 recordings and validated timestamp pairs; this bundle is incomplete")
    if len(rows) != 114 or {row["surah"] for row in rows} != set(range(1, 115)):
        raise ValueError("The index must report the state of every surah, including withheld ones")
    checked = [row for row in rows if row.get("status") == "integrity_checked"]
    if not checked:
        raise ValueError("There are no verified audio/timestamp pairs to publish")
    chapters = json.loads((root / "chapters.json").read_text())["chapters"]
    expected = {row["id"]: row["verses_count"] for row in chapters}
    if set(expected) != set(range(1, 115)):
        raise ValueError("Incomplete chapter metadata")
    inventory = load_inventory(root, reciter, fetch=False)
    objects = []
    if (root / "inventory.json").is_file():
        objects.append((f"{prefix}/inventory.json", root / "inventory.json", "application/json"))
    for row in sorted(checked, key=lambda item: item["surah"]):
        surah = row["surah"]
        number = f"{surah:03d}"
        metadata = root / f"{number}.provider.json"
        sidecar = root / f"{number}.json"
        audio = root / f"{number}.mp3"
        if any(path.is_symlink() for path in (metadata, sidecar, audio)):
            raise ValueError("Bundle members must not be symlinks")
        saved = json.loads(sidecar.read_text())
        if (saved.get("schema") != SCHEMA or saved.get("reciter") != reciter or saved.get("surah") != surah or
                saved.get("provider_url") != metadata_url(surah, reciter) or saved.get("provider_sha256") != sha256(metadata) or
                saved.get("provider_key") != f"{prefix}/{metadata.name}" or
                saved["audio"]["key"] != f"{prefix}/{audio.name}" or
                row.get("metadata_key") != f"{prefix}/{sidecar.name}" or
                row.get("audio_key") != saved["audio"]["key"] or
                row.get("audio_bytes") != saved["audio"]["bytes"]):
            raise ValueError("A bundle member's source identity changed")
        if saved.get("expected_ayahs") != expected[surah]:
            raise ValueError("The expected ayah count changed")
        source = validate_metadata(json.loads(metadata.read_bytes()), surah, expected[surah], reciter, inventory)
        if source["id"] != saved.get("recording_id") or source["id"] != row.get("recording_id"):
            raise ValueError("Recording IDs do not match")
        if audio.stat().st_size != saved["audio"]["bytes"] or sha256(audio) != saved["audio"]["sha256"]:
            raise ValueError("Audio digest or length does not match")
        validate_duration(source["verse_timings"], probe_duration(audio), "measured audio")
        objects.extend((f"{prefix}/{path.name}", path, content_type) for path, content_type in (
            (audio, "audio/mpeg"), (metadata, "application/json"), (sidecar, "application/json")))
    return index, objects


def publish(root, rights_confirmed=False, allow_partial=False, upload_workers=1):
    if not rights_confirmed:
        raise ValueError("Confirm permission to redistribute these recordings before public R2 hosting")
    index, objects = verify_bundle(root, allow_partial=allow_partial)
    environment = dict(os.environ, CLOUDFLARE_ACCOUNT_ID=ACCOUNT_ID)
    if subprocess.run(["wrangler", "whoami"], capture_output=True, env=environment).returncode:
        raise ValueError("Wrangler is not authenticated. Run wrangler login; do not use hard-coded upload credentials")
    # Never overwrite an existing version's index, or publish to the private user-data bucket.
    index_url = f"{CDN}/{index['prefix']}/index.json"
    try:
        existing_index = read_url(index_url)
    except urllib.error.HTTPError as error:
        try:
            if error.code != 404:
                raise
        finally:
            error.close()
    else:
        if hashlib.sha256(existing_index).hexdigest() != sha256(Path(root) / "index.json"):
            raise ValueError("This release is already published with a different index; choose a new release identity")
        # Recover an interrupted acknowledgement without repeating any write.
        for key, path, _ in objects:
            remote = read_url(f"{CDN}/{urllib.parse.quote(key, safe='/')}", limit=MAX_AUDIO_BYTES)
            if hashlib.sha256(remote).hexdigest() != sha256(path):
                raise ValueError("The existing release has a corrupt or missing public object")
        print(index_url)
        return index_url
    def upload_object(item):
        key, path, content_type = item
        url = f"{CDN}/{urllib.parse.quote(key, safe='/')}"
        try:
            existing = read_url(url, limit=MAX_AUDIO_BYTES)
        except urllib.error.HTTPError as error:
            try:
                if error.code != 404:
                    raise
            finally:
                error.close()
        else:
            if hashlib.sha256(existing).hexdigest() != sha256(path):
                raise ValueError(f"An immutable object already exists with different bytes: {key}")
            return
        subprocess.run(["wrangler", "r2", "object", "put", f"{BUCKET}/{key}", "--remote",
                        f"--file={path.resolve()}", f"--content-type={content_type}",
                        "--cache-control=public, max-age=31536000, immutable"],
                       check=True, timeout=600, env=environment)
        # The public r2.dev endpoint is eventually consistent: a fresh object can
        # 404 or serve stale bytes briefly. Retry the readback, not the write.
        remote = None
        for attempt in range(6):
            try:
                remote = read_url(url, limit=MAX_AUDIO_BYTES)
            except urllib.error.HTTPError as error:
                error.close()
                remote = None
            except (urllib.error.URLError, OSError, TimeoutError):
                remote = None
            if remote is not None and hashlib.sha256(remote).hexdigest() == sha256(path):
                break
            if attempt == 5:
                raise ValueError(f"Public CDN readback failed: {key}; index was not published")
            time.sleep(3 * (attempt + 1))
    # Keep at most N operations in flight. On failure, finish only operations
    # already running; do not eagerly queue hundreds more writes or activate.
    if upload_workers == 1:
        for item in objects:
            upload_object(item)
    else:
        if not 1 <= upload_workers <= 4:
            raise ValueError("Use 1–4 concurrent object uploads")
        remaining = iter(objects)
        with concurrent.futures.ThreadPoolExecutor(max_workers=upload_workers) as pool:
            pending = set()
            try:
                for _ in range(upload_workers):
                    item = next(remaining, None)
                    if item is not None: pending.add(pool.submit(upload_object, item))
                while pending:
                    finished, pending = concurrent.futures.wait(pending,
                        return_when=concurrent.futures.FIRST_COMPLETED)
                    for future in finished: future.result()
                    for _ in finished:
                        item = next(remaining, None)
                        if item is not None: pending.add(pool.submit(upload_object, item))
            except BaseException:
                for future in pending: future.cancel()
                raise
    # Publish the activation index only after every public object matches its local digest.
    subprocess.run(["wrangler", "r2", "object", "put", f"{BUCKET}/{index['prefix']}/index.json", "--remote",
                    f"--file={(Path(root) / 'index.json').resolve()}", "--content-type=application/json",
                    "--cache-control=public, max-age=300"], check=True, timeout=120, env=environment)
    print(index_url)
    return index_url


def load_inventory(root, reciter, fetch=True):
    path = Path(root) / "inventory.json"
    if not path.exists():
        if not fetch:
            if reciter == RECITER: return None  # Backwards-compatible first Alafasy candidate.
            raise ValueError("Missing provider inventory")
        save_snapshot(path, read_url(f"{CATALOG_URL}/{reciter}/audio_files"))
    files = [row for row in json.loads(path.read_bytes())["audio_files"]
             if not (row.get("chapter_id") is None and row.get("audio_url") is None)]
    inventory = {row["chapter_id"]: row for row in files}
    if len(files) != 114 or set(inventory) != set(range(1, 115)):
        raise ValueError("Provider inventory must contain exactly one recording per Quran chapter")
    return inventory


def prepare(args):
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,79}", args.release):
        raise ValueError("Use a new lowercase release name containing only letters, digits, and hyphens")
    if args.download and shutil.which("ffprobe") is None:
        raise ValueError("ffprobe is required before downloading a candidate recording bundle")
    root = args.output.resolve()
    root.mkdir(parents=True, exist_ok=True)
    prefix = f"audio/quran/matched/{args.release}"
    reciter = positive_integer(args.reciter, "QDC recording ID")
    marker = root / "release.json"
    identity = (json.dumps({"schema": SCHEMA, "release": args.release, "prefix": prefix, "reciter": reciter},
                           sort_keys=True) + "\n").encode()
    if not marker.exists() and any(root.iterdir()):
        raise ValueError("The output directory contains unrelated files")
    save_snapshot(marker, identity)
    chapter_file = root / "chapters.json"
    if not chapter_file.exists():
        save_snapshot(chapter_file, read_url(CHAPTERS_URL))
    chapters = json.loads(chapter_file.read_bytes())["chapters"]
    expected = {row["id"]: row["verses_count"] for row in chapters}
    if set(expected) != set(range(1, 115)):
        raise ValueError("Expected metadata for exactly 114 Quran chapters")
    if args.download and shutil.disk_usage(root).free < 3 * 1024**3:
        raise ValueError("At least 3 GiB of free staging space is required")
    inventory = load_inventory(root, reciter)

    def process(surah):
        provider = root / f"{surah:03d}.provider.json"
        candidate = args.metadata_dir / f"{surah:03d}.json" if args.metadata_dir else None
        try:
            metadata = provider.read_bytes() if provider.exists() else (
                candidate.read_bytes() if candidate else read_url(metadata_url(surah, reciter)))
            return prepare_track(root, prefix, surah, expected[surah], metadata,
                                 fetch_audio=download_audio if args.download else None,
                                 reciter=reciter, inventory=inventory)
        except (OSError, ValueError) as error:
            return {"surah": surah, "status": "blocked", "errors": [str(error)]}

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        rows = list(pool.map(process, range(1, 115)))
    index = {"schema": SCHEMA, "release": args.release, "prefix": prefix, "reciter": reciter,
             "complete": complete_tracks(rows), "tracks": rows}
    write_json(root / "index.json", index)
    print(json.dumps({"output": str(root), "complete": index["complete"],
                      "metadata_checked": sum(row["status"] == "metadata_checked" for row in rows),
                      "integrity_checked": sum(row["status"] == "integrity_checked" for row in rows),
                      "blocked": [row for row in rows if row["status"] == "blocked"]}, indent=2))
    return 0 if index["complete"] else 2


def prepare_all(args):
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,65}", args.release):
        raise ValueError("Use a lowercase collection release name of at most 66 characters")
    root = args.output.resolve()
    root.mkdir(parents=True, exist_ok=True)
    catalog = root / "catalog.provider.json"
    if not catalog.exists():
        if any(root.iterdir()):
            raise ValueError("Collection directory contains unrelated data")
        save_snapshot(catalog, read_url(CATALOG_URL))
    entries = json.loads(catalog.read_bytes())["reciters"]
    if not entries:
        raise ValueError("The provider catalog is empty")
    identities = [positive_integer(row.get("id"), "QDC recording ID") for row in entries]
    if len(set(identities)) != len(identities):
        raise ValueError("Duplicate recording variants in provider catalog")
    results = []
    for entry, reciter in zip(entries, identities):
        directory = root / f"qdc-{reciter}"
        stage = SimpleNamespace(output=directory, release=f"{args.release}-qdc-{reciter}",
            reciter=reciter, metadata_dir=None, download=args.download, workers=args.workers)
        try:
            prepare(stage)
            index = json.loads((directory / "index.json").read_text())
            results.append({"id": reciter, "name": entry["name"], "bundle": str(directory),
                "complete": index["complete"],
                "integrity_checked": sum(row["status"] == "integrity_checked" for row in index["tracks"]),
                "metadata_checked": sum(row["status"] == "metadata_checked" for row in index["tracks"]),
                "withheld_surahs": [row["surah"] for row in index["tracks"] if row["status"] == "blocked"]})
        except (ValueError, OSError, KeyError) as error:
            results.append({"id": reciter, "name": entry["name"], "complete": False, "error": str(error)})
    write_json(root / "collection.json", {"provider": CATALOG_URL, "recordings": results})
    print(json.dumps({"collection": str(root), "variants": len(results), "results": results}, indent=2))
    return 0 if all(row["complete"] for row in results) else 2


def publish_all(args):
    """One variant at a time; optionally discard only verified upload staging MP3s."""
    if not args.confirm_redistribution_rights:
        raise ValueError("Confirm permission to redistribute all recording variants before public R2 hosting")
    environment = dict(os.environ, CLOUDFLARE_ACCOUNT_ID=ACCOUNT_ID)
    for attempt in range(4):
        if subprocess.run(["wrangler", "whoami"], capture_output=True, env=environment).returncode == 0:
            break
        if attempt == 3:
            raise ValueError("Wrangler is not authenticated. Run wrangler login before publishing")
        time.sleep(5 * (attempt + 1))
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,65}", args.release):
        raise ValueError("Invalid collection release name")
    root = args.output.resolve()
    root.mkdir(parents=True, exist_ok=True)
    catalog = root / "catalog.provider.json"
    if not catalog.exists():
        if any(root.iterdir()): raise ValueError("Collection directory contains unrelated data")
        save_snapshot(catalog, read_url(CATALOG_URL))
    entries = json.loads(catalog.read_bytes())["reciters"]
    ids = [positive_integer(row.get("id"), "QDC recording ID") for row in entries]
    if not ids or len(ids) != len(set(ids)):
        raise ValueError("Empty or ambiguous collection catalog")
    if len(ids) != args.expected_variants:
        raise ValueError("The collection scope changed; confirm permission for the new variant count before publishing")
    results = []
    for entry, reciter in zip(entries, ids):
        directory = root / f"qdc-{reciter}"
        marker = directory / "published.json"
        release = f"{args.release}-qdc-{reciter}"
        index_url = f"{CDN}/audio/quran/matched/{release}/index.json"
        if marker.exists():
            saved = json.loads(marker.read_text())
            remote = read_url(index_url)
            if (saved.get("reciter") != reciter or saved.get("index_url") != index_url or
                    saved.get("index_sha256") != hashlib.sha256(remote).hexdigest()):
                raise ValueError("A published release's identity changed; do not overwrite it")
            results.append(saved)
            continue
        stage = SimpleNamespace(output=directory, release=release, reciter=reciter,
            metadata_dir=None, download=True, workers=args.workers)
        prepare(stage)
        index = json.loads((directory / "index.json").read_text())
        ready = [row for row in index["tracks"] if row["status"] == "integrity_checked"]
        if not ready:
            results.append({"reciter": reciter, "name": entry["name"], "published": False,
                            "error": "No acceptable audio/timestamp pairs"})
            continue
        publish(directory, rights_confirmed=True, allow_partial=args.allow_partial,
                upload_workers=args.upload_workers)
        if hashlib.sha256(read_url(index_url)).hexdigest() != sha256(directory / "index.json"):
            raise ValueError("The published release index failed readback verification")
        saved = {"reciter": reciter, "name": entry["name"], "published": True,
                 "index_url": index_url, "index_sha256": sha256(directory / "index.json"),
                 "complete": index["complete"], "verified_pairs": len(ready),
                 "withheld_surahs": [row["surah"] for row in index["tracks"] if row["status"] != "integrity_checked"]}
        write_json(marker, saved)
        results.append(saved)
        write_json(root / "publication.json", {"recordings": results})
        if args.discard_uploaded_audio:
            for row in ready:
                path = directory / f"{row['surah']:03d}.mp3"
                sidecar = json.loads((directory / f"{row['surah']:03d}.json").read_text())
                if path.is_symlink() or sha256(path) != sidecar["audio"]["sha256"]:
                    raise ValueError("A staging file changed; it will not be deleted")
                path.unlink()
    write_json(root / "publication.json", {"recordings": results})
    print(json.dumps({"publication": str(root / "publication.json"), "results": results}, indent=2))
    return 0 if all(row.get("published") for row in results) else 2


def read_url_retry(url, limit=16 * 1024 * 1024, attempts=4):
    """Activation re-verifies thousands of small CDN objects; transient TLS and
    DNS failures are expected and must not abort a long verification pass."""
    for attempt in range(attempts):
        try:
            return read_url(url, limit=limit)
        except urllib.error.HTTPError:
            raise
        except (urllib.error.URLError, OSError, TimeoutError):
            if attempt == attempts - 1:
                raise
            time.sleep(3 * (attempt + 1))


def activation_catalog(root, expected_variants=14):
    """Compile a content-bound mirror catalog only from acknowledged R2 releases."""
    root = Path(root)
    entries = json.loads((root / "catalog.provider.json").read_text())["reciters"]
    ids = [positive_integer(row.get("id"), "QDC recording ID") for row in entries]
    if len(ids) != expected_variants or len(ids) != len(set(ids)):
        raise ValueError("The activation scope does not match the authorized variant count")

    def verify_track(row, reciter, prefix, expected, inventory):
        surah = row["surah"]
        if surah not in expected:
            raise ValueError("Ambiguous published chapter")
        number = f"{surah:03d}"
        key = row.get("metadata_key")
        if key != f"{prefix}/{number}.json": raise ValueError("Unexpected sidecar key")
        sidecar = json.loads(read_url_retry(f"{CDN}/{key}"))
        provider_key = f"{prefix}/{number}.provider.json"
        audio_key = f"{prefix}/{number}.mp3"
        audio = sidecar["audio"]
        if (sidecar.get("schema") != SCHEMA or sidecar.get("reciter") != reciter or
                sidecar.get("surah") != surah or sidecar.get("expected_ayahs") != expected[surah] or
                sidecar.get("provider_url") != metadata_url(surah, reciter) or
                sidecar.get("provider_key") != provider_key or audio.get("key") != audio_key or
                row.get("audio_key") != audio_key or row.get("audio_bytes") != audio.get("bytes")):
            raise ValueError("Published audio/timing identity mismatch")
        provider = read_url_retry(f"{CDN}/{provider_key}")
        if hashlib.sha256(provider).hexdigest() != sidecar.get("provider_sha256"):
            raise ValueError("Published provider metadata digest changed")
        source = validate_metadata(json.loads(provider), surah, expected[surah], reciter, inventory)
        if source["id"] != sidecar.get("recording_id") or source["id"] != row.get("recording_id"):
            raise ValueError("Published recording IDs disagree")
        if not re.fullmatch(r"[0-9a-f]{64}", audio.get("sha256", "")) or audio.get("bytes", 0) <= 0:
            raise ValueError("Published audio integrity information is missing")
        validate_duration(source["verse_timings"], audio["duration_ms"], "published measured audio")
        return str(surah), {"recording_id": source["id"], "provider_key": provider_key,
            "provider_sha256": sidecar["provider_sha256"], "audio_key": audio_key,
            "audio_sha256": audio["sha256"], "audio_bytes": audio["bytes"]}

    recordings = []
    for entry, reciter in zip(entries, ids):
        directory = root / f"qdc-{reciter}"
        marker = directory / "published.json"
        tracks = {}
        if marker.exists():
            published = json.loads(marker.read_text())
            index_url = published.get("index_url", "")
            if (published.get("reciter") != reciter or not index_url.startswith(CDN + "/audio/quran/matched/") or
                    not index_url.endswith("/index.json")):
                raise ValueError("Unexpected published release identity")
            raw_index = read_url_retry(index_url)
            if hashlib.sha256(raw_index).hexdigest() != published.get("index_sha256"):
                raise ValueError("Published index digest changed")
            index = json.loads(raw_index)
            prefix = index["prefix"]
            if index.get("schema") != SCHEMA or index.get("reciter") != reciter or index_url != f"{CDN}/{prefix}/index.json":
                raise ValueError("Published index belongs to a different provider recording")
            inventory = load_inventory(directory, reciter, fetch=False)
            expected = {row["id"]: row["verses_count"] for row in json.loads((directory / "chapters.json").read_text())["chapters"]}
            checked = [row for row in index["tracks"] if row.get("status") == "integrity_checked"]
            if len(checked) != len({row["surah"] for row in checked}):
                raise ValueError("Ambiguous published chapter")
            with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
                for surah, track in pool.map(
                        lambda row: verify_track(row, reciter, prefix, expected, inventory), checked):
                    tracks[surah] = track
        recordings.append({"id": reciter, "name": entry["name"], "tracks": tracks,
            "complete": len(tracks) == 114, "withheld_surahs": [s for s in range(1, 115) if str(s) not in tracks]})
    if not any(row["tracks"] for row in recordings):
        raise ValueError("No acknowledged R2 audio/timing pairs are available to activate")
    return {"schema": "starception.qdc-mirror-catalog.v1", "reciters": recordings}


def activate(args):
    if args.upload and not args.confirm_redistribution_rights:
        raise ValueError("Confirm permission before activating the public recording mirror")
    root = args.output.resolve()
    catalog = activation_catalog(root, args.expected_variants)
    path = root / "catalog.activation.json"
    write_json(path, catalog)
    if not args.upload:
        print(path)
        return 0
    environment = dict(os.environ, CLOUDFLARE_ACCOUNT_ID=ACCOUNT_ID)
    if subprocess.run(["wrangler", "whoami"], capture_output=True, env=environment).returncode:
        raise ValueError("Wrangler is not authenticated")
    key = "audio/quran/matched/catalog.json"
    url = f"{CDN}/{key}"
    try:
        previous = read_url(url)
    except urllib.error.HTTPError as error:
        try:
            if error.code != 404: raise
        finally: error.close()
    else:
        prior = json.loads(previous)
        if prior.get("schema") != catalog["schema"]:
            raise ValueError("An unrelated mirror catalog exists; it will not be overwritten")
        backup = root / f"catalog.previous-{hashlib.sha256(previous).hexdigest()}.json"
        save_snapshot(backup, previous)
        offered = {row["id"]: row for row in catalog["reciters"]}
        for row in prior.get("reciters", []):
            if row["id"] not in offered or not offered[row["id"]]["tracks"]:
                offered[row["id"]] = row
        catalog["reciters"] = list(offered.values())
        write_json(path, catalog)
    subprocess.run(["wrangler", "r2", "object", "put", f"{BUCKET}/{key}", "--remote",
        f"--file={path}", "--content-type=application/json", "--cache-control=public, max-age=60"],
        check=True, timeout=120, env=environment)
    if hashlib.sha256(read_url(url)).hexdigest() != sha256(path):
        raise ValueError("Mirror activation needs readback verification; do not repeat the write blindly")
    print(url)
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    stage = commands.add_parser("prepare", help="Stage locally; no uploads")
    stage.add_argument("--output", type=Path, required=True)
    stage.add_argument("--release", required=True)
    stage.add_argument("--reciter", type=int, default=RECITER, help="QDC recording-variant ID, not person ID")
    stage.add_argument("--metadata-dir", type=Path, help="Use an existing per-surah QDC JSON audit snapshot")
    stage.add_argument("--download", action="store_true", help="Download and ffprobe each metadata-checked recording")
    stage.add_argument("--workers", type=int, choices=range(1, 5), default=2)
    all_recordings = commands.add_parser("prepare-all", help="Stage all variants currently listed by QDC; no uploads")
    all_recordings.add_argument("--output", type=Path, required=True)
    all_recordings.add_argument("--release", required=True)
    all_recordings.add_argument("--download", action="store_true")
    all_recordings.add_argument("--workers", type=int, choices=range(1, 5), default=2)
    upload = commands.add_parser("publish", help="Publish a complete bundle to starception-assets using Wrangler")
    upload.add_argument("--output", type=Path, required=True)
    upload.add_argument("--confirm-redistribution-rights", action="store_true")
    upload.add_argument("--allow-partial", action="store_true",
                        help="Publish verified pairs only, with incomplete coverage explicitly retained in the index")
    upload.add_argument("--upload-workers", type=int, choices=range(1, 5), default=2)
    batch = commands.add_parser("publish-all", help="Prepare and publish each catalog variant in bounded batches")
    batch.add_argument("--output", type=Path, required=True)
    batch.add_argument("--release", required=True)
    batch.add_argument("--workers", type=int, choices=range(1, 5), default=2)
    batch.add_argument("--upload-workers", type=int, choices=range(1, 5), default=4)
    batch.add_argument("--expected-variants", type=int, default=14,
                       help="Must match the explicitly authorized recording-variant count")
    batch.add_argument("--confirm-redistribution-rights", action="store_true")
    batch.add_argument("--allow-partial", action="store_true")
    batch.add_argument("--discard-uploaded-audio", action="store_true",
                       help="Free only newly generated staging MP3s after verified R2 publication; keep metadata and old recordings")
    activation = commands.add_parser("activate", help="Compile a mirror catalog from verified R2 publications")
    activation.add_argument("--output", type=Path, required=True)
    activation.add_argument("--expected-variants", type=int, default=14)
    activation.add_argument("--upload", action="store_true", help="Activate only after successful publication readback")
    activation.add_argument("--confirm-redistribution-rights", action="store_true")
    args = parser.parse_args()
    try:
        if args.command == "prepare":
            return prepare(args)
        if args.command == "prepare-all":
            return prepare_all(args)
        if args.command == "publish-all":
            return publish_all(args)
        if args.command == "activate":
            return activate(args)
        publish(args.output, rights_confirmed=args.confirm_redistribution_rights,
                allow_partial=args.allow_partial, upload_workers=args.upload_workers)
        return 0
    except (ValueError, OSError, KeyError, subprocess.SubprocessError) as error:
        print(f"Stopped: {error}")
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
