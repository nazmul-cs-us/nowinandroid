"""Offline regression tests for the Fortress chapter HTML parser."""

import unittest

from scripts.build_fortress_v2 import ChapterParser


class ChapterParserTest(unittest.TestCase):
    def test_translation_only_entry_keeps_its_own_arabic(self):
        parser = ChapterParser()
        parser.feed("""
            <font size="6">أ</font><font face="algerian">109: First</font>
            <font size="6">ب</font><font face="book antiqua">110: Instruction.</font>
            <font size="6">ت</font><font face="algerian">111: Next</font>
        """)
        parser.close()
        self.assertEqual([d["arabic"] for d in parser.duas], ["أ", "ب", "ت"])
        self.assertEqual(parser.duas[1]["translation"], "Instruction.")

    def test_colon_number_and_unnumbered_continuation_share_one_invocation(self):
        parser = ChapterParser()
        parser.feed("""
            <font size="6">"أ"</font>
            <font face="algerian">119: First</font>
            <font face="book antiqua">One.</font>
            <font size="6">&quot;ب&quot;.</font>
            <font face="algerian">Second</font>
            <font face="book antiqua">Two.</font>
            <p>Reference: Example 3/244</p>
            <font size="6">ت</font>
            <p>120.</p><font face="algerian">Next</font>
        """)
        parser.close()
        first, second = parser.duas
        self.assertEqual(first["arabic"], "أ ب")
        self.assertEqual(first["transliteration"], "First Second")
        self.assertEqual(first["translation"], "One. Two.")
        self.assertEqual(first["reference"], "Example 3/244")
        self.assertEqual(second["arabic"], "ت")
        self.assertEqual(second["transliteration"], "Next")
