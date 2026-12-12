"""Regression tests for adjectives and noun abbreviations in Units 4–8."""
import unittest

from pipeline.scripts.enrich_morphology import add_stress, adjective, noun


class AdjectiveTest(unittest.TestCase):
    def test_passive_participles_keep_voice_and_tense(self):
        for lemma, stressed, feminine, short in [
            ("включённый", "включённый", "включённая", "включён"),
            ("вскрытый", "вскры́тый", "вскрытая", "вскрыт"),
        ]:
            with self.subTest(lemma=lemma):
                forms = adjective(lemma, stressed)
                self.assertEqual(feminine, forms["declension"]["f"]["nom"])
                self.assertEqual(short, forms["short_forms"]["m"])
                self.assertIsNone(forms["comparative"]["compound"])
                self.assertIsNone(forms["superlative"]["simple"])

    def test_numeric_compounds_only_inherit_long_forms(self):
        for lemma, stressed, instrumental in [
            ("двухместный", "двухме́стный", "двухместными"),
            ("десятидневный", "десятидне́вный", "десятидневными"),
        ]:
            with self.subTest(lemma=lemma):
                forms = adjective(lemma, stressed)
                table = forms["declension"]
                self.assertEqual(24, sum(bool(v) for row in table.values() for v in row.values()))
                self.assertEqual(instrumental, table["pl"]["ins"])
                self.assertEqual(lemma, table["m"]["acc"])
                self.assertIsNone(forms["short_forms"])
                self.assertIsNone(forms["comparative"]["simple"])
                self.assertIsNone(forms["superlative"]["compound"])

    def test_unknown_stem_not_guessed(self):
        self.assertIsNone(adjective("абвгдместный", "абвгдме́стный"))


class AbbreviationTest(unittest.TestCase):
    def test_declining_and_fixed_abbreviations(self):
        table = noun("вуз", {})
        self.assertEqual("вуза", table["singular"]["gen"])
        self.assertEqual("вузами", table["plural"]["ins"])
        fixed = noun("сми", {})
        self.assertTrue(fixed["indeclinable"])
        self.assertIsNone(fixed["plural"])


class StressTest(unittest.TestCase):
    def test_stress_depends_on_lemma_and_slot(self):
        verb = {"present_or_future": {"pl2": "селите"}, "imperative": {"pl": "селите"}}
        adj = {"comparative": {"simple": "уже"}}
        words = [
            {"lemma": "селить", "morphology": {"verb": verb}, "morphology_verified": False},
            {"lemma": "узкий", "morphology": {"adj": adj}, "morphology_verified": False},
        ]
        add_stress(words, None)
        self.assertEqual("се́лите", verb["present_or_future"]["pl2"])
        self.assertEqual("сели́те", verb["imperative"]["pl"])
        self.assertEqual("у́же", adj["comparative"]["simple"])
