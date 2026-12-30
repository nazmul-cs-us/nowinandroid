import hashlib
import importlib.util
from pathlib import Path
import sqlite3
import tempfile
import unittest


SCRIPT = Path(__file__).parents[1] / "create_bukhari_db.py"
SPEC = importlib.util.spec_from_file_location("create_bukhari_db", SCRIPT)
builder = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(builder)


class CreateBukhariDatabaseTest(unittest.TestCase):
    def test_builds_searchable_chapter_metadata_without_changing_narration(self):
        arabic = "حَدَّثَنَا أَبُو مَعْمَرٍ سيد الاستغفار"
        key_hash = hashlib.sha256(builder.comparison_key(arabic).encode("utf-8")).hexdigest()
        metadata = {
            6069: {
                "book_id": 80,
                "title_english": "Afdal Al-Istighfar",
                "title_arabic": "أَفْضَلِ الاِسْتِغْفَارِ",
                "search_terms": ["istigfar", "istighfar"],
                "source_url": "https://sunnah.com/bukhari:6306",
                "expected_arabic_key_sha256": key_hash,
            },
        }
        data = {
            "metadata": {},
            "chapters": [
                {"id": 80, "english": "Invocations", "arabic": "كتاب الدعوات"},
            ],
            "hadiths": [
                {
                    "id": 6069,
                    "chapterId": 80,
                    "arabic": arabic,
                    "english": {"narrator": "Narrated Shaddad bin Aus:", "text": "The supplication."},
                },
                {
                    "id": 6070,
                    "chapterId": 80,
                    "arabic": "عربي",
                    "english": {"narrator": "Narrated another narrator:", "text": "Another text."},
                },
            ],
        }

        with tempfile.TemporaryDirectory() as directory:
            database_path = Path(directory) / "sahih_bukhari.db"
            builder.create_database(data, database_path, metadata)
            db = sqlite3.connect(database_path)
            try:
                self.assertEqual(
                    "Narrated Shaddad bin Aus:\n\nThe supplication.",
                    db.execute("SELECT text_plain FROM hadiths WHERE id = 6069").fetchone()[0],
                )
                self.assertEqual(
                    1,
                    db.execute(
                        "SELECT COUNT(*) FROM hadith_search_terms "
                        "WHERE hadith_id = 6069 AND term = 'Afdal Al-Istighfar'"
                    ).fetchone()[0],
                )
                self.assertEqual(
                    1,
                    db.execute(
                        "SELECT COUNT(*) FROM hadith_search_terms "
                        "WHERE hadith_id = 6069 AND term = 'istigfar'"
                    ).fetchone()[0],
                )
                self.assertEqual(
                    0,
                    db.execute(
                        "SELECT COUNT(*) FROM hadith_search_terms "
                        "WHERE hadith_id = 6070 AND term = 'istigfar'"
                    ).fetchone()[0],
                )
            finally:
                db.close()

    def test_rejects_metadata_when_narration_identity_does_not_match(self):
        data = {
            "chapters": [{"id": 80, "english": "Invocations", "arabic": "كتاب الدعوات"}],
            "hadiths": [{"id": 6069, "chapterId": 80, "arabic": "wrong text"}],
        }
        metadata = {
            6069: {
                "book_id": 80,
                "title_english": "Afdal Al-Istighfar",
                "title_arabic": "أَفْضَلِ الاِسْتِغْفَارِ",
                "search_terms": [],
                "source_url": "https://sunnah.com/bukhari:6306",
                "expected_arabic_key_sha256": "not-the-row-hash",
            },
        }
        with self.assertRaisesRegex(ValueError, "Arabic identity check failed"):
            builder.search_terms_for_hadiths(data, metadata)


if __name__ == "__main__":
    unittest.main()
