#!/usr/bin/env python3
"""Build the app's Sahih al-Bukhari SQLite database from pinned source data."""

import argparse
import hashlib
import json
import sqlite3
import unicodedata
import urllib.request
from pathlib import Path


SCRIPT_DIR = Path(__file__).resolve().parent
OUTPUT_PATH = SCRIPT_DIR.parent / "app/src/main/assets/databases/hadith/sahih_bukhari.db"
CHAPTER_METADATA_PATH = SCRIPT_DIR / "bukhari_chapter_metadata.json"
DATA_URL = (
    "https://raw.githubusercontent.com/AhmedBaset/hadith-json/v1.2.0/"
    "db/by_book/the_9_books/bukhari.json"
)
EXPECTED_SOURCE_SHA256 = "8b0038db684b9a37efe2f047627c8076496b2a6d05bff576272de17b6da699f7"
EXPECTED_HADITH_COUNT = 7_277


def validate_source_bytes(source: bytes) -> dict:
    """Refuse to build from a moving or otherwise unexpected source revision."""
    actual = hashlib.sha256(source).hexdigest()
    if actual != EXPECTED_SOURCE_SHA256:
        raise ValueError(
            f"Unexpected Bukhari source checksum {actual}; "
            f"expected pinned v1.2.0 checksum {EXPECTED_SOURCE_SHA256}"
        )
    data = json.loads(source.decode("utf-8"))
    count = len(data.get("hadiths", []))
    if count != EXPECTED_HADITH_COUNT:
        raise ValueError(f"Expected {EXPECTED_HADITH_COUNT} hadiths, found {count}")
    return data


def download_data() -> dict:
    """Download and verify the pinned AhmedBaset source."""
    print("Downloading pinned Sahih al-Bukhari data...")
    with urllib.request.urlopen(DATA_URL, timeout=60) as response:
        data = validate_source_bytes(response.read())
    print(f"Verified {len(data['hadiths'])} hadiths from AhmedBaset v1.2.0")
    return data


def comparison_key(text: str) -> str:
    """Match the letter-only Arabic identity check used by BukhariSearchReference."""
    return "".join(character for character in text if character.isalpha() and character != "ـ")


def normalize_arabic_search_term(text: str) -> str:
    """Keep Arabic letters while removing vocalization and elongation for search."""
    return "".join(
        character.lower()
        for character in text
        if character != "ـ" and not unicodedata.category(character).startswith("M")
    )


def read_chapter_metadata(path: Path = CHAPTER_METADATA_PATH) -> dict[int, dict]:
    payload = json.loads(path.read_text(encoding="utf-8"))
    records = payload.get("records", [])
    result = {}
    for record in records:
        local_id = int(record["local_id"])
        if local_id in result:
            raise ValueError(f"Duplicate chapter metadata for local record {local_id}")
        result[local_id] = record
    return result


def search_terms_for_hadiths(data: dict, chapter_metadata: dict[int, dict]) -> list[tuple]:
    """Build per-record book/chapter search terms, validating curated crosswalks."""
    chapters = {chapter.get("id"): chapter for chapter in data.get("chapters", [])}
    hadiths = data.get("hadiths", [])
    hadiths_by_id = {int(hadith["id"]): hadith for hadith in hadiths}

    for local_id, override in chapter_metadata.items():
        hadith = hadiths_by_id.get(local_id)
        if hadith is None:
            raise ValueError(f"Chapter metadata points to missing local record {local_id}")
        if hadith.get("chapterId") != override.get("book_id"):
            raise ValueError(
                f"Record {local_id} is in book {hadith.get('chapterId')}, "
                f"not expected book {override.get('book_id')}"
            )
        actual_key = hashlib.sha256(comparison_key(hadith.get("arabic", "")).encode("utf-8")).hexdigest()
        if actual_key != override.get("expected_arabic_key_sha256"):
            raise ValueError(f"Arabic identity check failed for local record {local_id}")

    terms: set[tuple] = set()

    def add_term(local_id: int, term: str, kind: str, source_url: str = "") -> None:
        term = " ".join((term or "").split())
        if not term:
            return
        terms.add((local_id, term, kind, source_url))

    for hadith in hadiths:
        local_id = int(hadith["id"])
        book = chapters.get(hadith.get("chapterId"), {})
        add_term(local_id, book.get("english", ""), "book")
        arabic_book = book.get("arabic", "")
        add_term(local_id, arabic_book, "book")
        normalized_arabic_book = normalize_arabic_search_term(arabic_book)
        if normalized_arabic_book != arabic_book:
            add_term(local_id, normalized_arabic_book, "book-normalized")

    for local_id, override in chapter_metadata.items():
        source_url = override["source_url"]
        add_term(local_id, override["title_english"], "chapter", source_url)
        add_term(local_id, override["title_arabic"], "chapter", source_url)
        add_term(
            local_id,
            normalize_arabic_search_term(override["title_arabic"]),
            "chapter-normalized",
            source_url,
        )
        for term in override.get("search_terms", []):
            add_term(local_id, term, "chapter-alias", source_url)

    return sorted(terms)


def create_database(
    data: dict,
    output_path: str | Path,
    chapter_metadata: dict[int, dict] | None = None,
) -> Path:
    """Build the app database without modifying narration text."""
    output_path = Path(output_path)
    hadiths = data.get("hadiths", [])
    chapter_metadata = chapter_metadata if chapter_metadata is not None else read_chapter_metadata()
    terms = search_terms_for_hadiths(data, chapter_metadata)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    if output_path.exists():
        output_path.unlink()

    connection = sqlite3.connect(output_path)
    try:
        cursor = connection.cursor()
        cursor.execute(
            """
            CREATE TABLE metadata (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """
        )
        metadata = data.get("metadata", {})
        english = metadata.get("english", {}) or {}
        arabic = metadata.get("arabic", {}) or {}
        metadata_entries = [
            ("collection_id", "1"),
            ("name", english.get("title", "Sahih al-Bukhari")),
            ("name_arabic", arabic.get("title", "صحيح البخاري")),
            ("name_english", english.get("title", "Sahih al-Bukhari")),
            ("author", english.get("author", "Imam Muhammad ibn Ismail al-Bukhari")),
            ("author_arabic", arabic.get("author", "الإمام محمد بن إسماعيل البخاري")),
            ("has_elaboration", "0"),
            ("hadith_count", str(len(hadiths))),
            ("source_revision", "AhmedBaset/hadith-json v1.2.0"),
            ("source_sha256", EXPECTED_SOURCE_SHA256),
        ]
        cursor.executemany("INSERT INTO metadata (key, value) VALUES (?, ?)", metadata_entries)

        cursor.execute(
            """
            CREATE TABLE hadiths (
                id INTEGER NOT NULL PRIMARY KEY,
                text_arabic TEXT NOT NULL,
                text_plain TEXT,
                elaboration TEXT
            )
            """
        )
        hadith_rows = []
        for hadith in hadiths:
            english_hadith = hadith.get("english", {}) or {}
            narrator = english_hadith.get("narrator", "")
            text = english_hadith.get("text", "")
            text_plain = f"{narrator}\n\n{text}".strip() if narrator or text else None
            hadith_rows.append(
                (int(hadith["id"]), hadith.get("arabic", ""), text_plain, None)
            )
        cursor.executemany(
            "INSERT INTO hadiths (id, text_arabic, text_plain, elaboration) VALUES (?, ?, ?, ?)",
            hadith_rows,
        )

        cursor.execute(
            """
            CREATE TABLE hadith_search_terms (
                hadith_id INTEGER NOT NULL,
                term TEXT NOT NULL,
                term_kind TEXT NOT NULL,
                source_url TEXT NOT NULL DEFAULT '',
                PRIMARY KEY (hadith_id, term, term_kind),
                FOREIGN KEY (hadith_id) REFERENCES hadiths(id)
            )
            """
        )
        cursor.executemany(
            "INSERT INTO hadith_search_terms (hadith_id, term, term_kind, source_url) "
            "VALUES (?, ?, ?, ?)",
            terms,
        )
        cursor.execute(
            "CREATE INDEX index_hadith_search_terms_hadith_id "
            "ON hadith_search_terms(hadith_id)"
        )

        cursor.execute(
            """
            CREATE VIRTUAL TABLE hadiths_fts USING fts5(
                text_plain,
                content='hadiths',
                content_rowid='id'
            )
            """
        )
        cursor.execute("INSERT INTO hadiths_fts(hadiths_fts) VALUES('rebuild')")
        connection.commit()

        count = cursor.execute("SELECT COUNT(*) FROM hadiths").fetchone()[0]
        if count != len(hadiths):
            raise ValueError(f"Inserted {count} hadiths, expected {len(hadiths)}")
        print(f"Created {count} hadiths and {len(terms)} search metadata terms")
    finally:
        connection.close()

    print(f"Database size: {output_path.stat().st_size / (1024 * 1024):.2f} MB")
    return output_path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input-json", type=Path, help="Use an existing pinned source JSON")
    parser.add_argument("--output", type=Path, default=OUTPUT_PATH)
    args = parser.parse_args()

    if args.input_json:
        data = validate_source_bytes(args.input_json.read_bytes())
    else:
        data = download_data()
    output = create_database(data, args.output)
    print(f"Database created successfully: {output}")


if __name__ == "__main__":
    main()
