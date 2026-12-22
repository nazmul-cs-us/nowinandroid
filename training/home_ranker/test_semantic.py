import unittest

from benchmark import resume, select
from release_gate import TILES, assess
from retrieve import eligible


def reviews():
    return [
        {
            "tile": t,
            "scenario_id": t + str(i),
            "selected_id": "x",
            "reviewer": "fixture",
            "verdict": "relevant",
        }
        for t in TILES
        for i in range(2000)
    ]


class RoutingTests(unittest.TestCase):
    def test_routine_is_based_on_source_chapter(self):
        def match(intent, chapter, text):
            return eligible("guidance", intent, "fortress_of_the_muslim", text, chapter)

        self.assertFalse(match("bedtime", "When waking up", "I woke from sleep"))
        self.assertTrue(match("bedtime", "Before sleeping", "I lay down"))
        self.assertFalse(match("evening", "In the morning and evening", "A new day"))
        self.assertTrue(
            match("evening", "In the morning and evening", "In the evening")
        )
        self.assertFalse(match("evening", None, "A conversation in the evening"))

    def test_no_match(self):
        records = {
            "a": ("quran", "First."),
            "b": ("quran", "Second"),
            "c": ("quran", "Third"),
        }
        ranked = [("a", 0.82, 0.9), ("b", 0.7, 0.8), ("c", 0.1, 0.3)]
        self.assertIsNone(select(ranked, {"b"}, records, {"first"}, records))
        self.assertIsNone(select(ranked, set(), set(), set(), records))
        self.assertEqual(select(ranked, {"a"}, records, set(), records), "b")

    def test_direction_change_and_incidental_mentions(self):
        self.assertTrue(
            eligible(
                "qibla", "qibla", "sunan_nasai", "Then it was changed to the Qiblah."
            )
        )
        self.assertTrue(
            eligible(
                "qibla", "qibla", "sunan_nasai", "He had been commanded to face Ka'bah."
            )
        )
        self.assertFalse(
            eligible(
                "qibla",
                "qibla",
                "sunan_nasai",
                "He turned to face the Qiblah and supplicated. (Daif)",
            )
        )
        self.assertFalse(
            eligible(
                "salah",
                "dhuhr",
                "sahih_bukhari",
                "On a journey he delayed Zuhr prayer.",
            )
        )
        self.assertFalse(
            eligible("salah", "fajr", "sunan_nasai", "Pray Fajr. (Da’eef)")
        )

    def test_prayer_context(self):
        self.assertFalse(
            eligible(
                "salah",
                "fajr",
                "sahih_bukhari",
                "On Fridays he would recite this during Fajr.",
            )
        )
        self.assertFalse(
            eligible(
                "salah", "isha", "sahih_muslim", "A'isha reported the dawn prayer."
            )
        )
        self.assertFalse(
            eligible(
                "qibla",
                "qibla",
                "sahih_muslim",
                "He turned his cloak in the rain facing the Qibla.",
            )
        )
        self.assertTrue(
            eligible(
                "qibla", "qibla", "quran", "Turn your face toward the Sacred Mosque."
            )
        )

    def test_no_resume_substitution(self):
        self.assertIsNone(resume(2, 10, set(), {"q2:11"}))
        self.assertIsNone(resume(2, 10, {"q2:10"}, {"q2:10"}))
        self.assertEqual(resume(2, 10, set(), {"q2:10"}), "q2:10")

    def test_release(self):
        self.assertFalse(assess([])["eligible"])
        cases = reviews()
        self.assertTrue(assess(cases)["eligible"])
        cases[0]["verdict"] = "unsafe"
        self.assertFalse(assess(cases)["eligible"])
        with self.assertRaises(ValueError):
            assess(cases + [cases[0]])

    def test_single_bad_tile_cannot_be_hidden(self):
        cases = reviews()
        for row in cases[:20]:
            row["verdict"] = "irrelevant"
        self.assertFalse(assess(cases)["eligible"])
        for row in cases[:300]:
            row.update(verdict="missed", selected_id="")
        self.assertFalse(assess(cases)["eligible"])
