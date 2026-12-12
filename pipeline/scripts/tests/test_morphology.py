"""Regression tests for adjectives and noun abbreviations in Units 4–8."""
import unittest

from pipeline.scripts.enrich_morphology import add_stress, adjective, noun, verb, stress_plural_imperative, overlay
from pipeline.scripts.course_forms import limit_generated_forms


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


    def test_imperatives_keep_stress_and_reflexive_suffix(self):
        for sg, pl, expected in [
            ("приходи́", "прихо́дите", "приходи́те"),
            ("труди́сь", "тру́дитесь", "труди́тесь"),
            ("брось", "бросьте", "бро́сьте"),
            ("сдай", "сдайте", "сда́йте"),
            ("неси", "неси́те", "неси́те"),
            ("проси́", "да́йте", "да́йте"),
        ]:
            with self.subTest(sg=sg):
                table = dict(sg=sg, pl=pl)
                stress_plural_imperative(table)
                self.assertEqual(expected, table["pl"])

    def test_context_and_explicit_textbook_stress(self):
        def run(lemma, pos, forms):
            add_stress([dict(lemma=lemma, pos=pos, morphology={pos: forms},
                             morphology_verified=False)], None)
        noun_forms = {"singular": {"gen": "белка", "dat": "бе́лку"}}
        run("белок", "noun", noun_forms)
        self.assertEqual({"gen": "белка́", "dat": "бе́лку"}, noun_forms["singular"])
        forms = {"imperative": {"sg": "вари", "pl": "ва́рите"}}
        run("варить", "verb", forms)
        self.assertEqual({"sg": "вари́", "pl": "ва́рите"}, forms["imperative"])

    def test_fixed_stress_and_opposite_aspect(self):
        word = dict(lemma="дворцово-парковый", lemma_stressed="дворцо́во-па́рковый",
                    morphology={"adj": {"declension": {"pl": {"dat": "дворцово-парковым"}}}},
                    morphology_verified=False)
        add_stress([word], None)
        self.assertEqual("дворцо́во-па́рковым", word["morphology"]["adj"]["declension"]["pl"]["dat"])
        self.assertEqual("смирившись", verb("смириться", {})["gerunds"]["pf"])
        paired = verb("смиряться", {"aspect": "impf", "aspect_pair": "смири́ться"})
        self.assertEqual("смирившись", paired["gerunds"]["pf"])

    def test_sense_restrictions_precede_notes(self):
        data = adjective("рисовый", "ри́совый")
        limit_generated_forms(dict(pos="adj", unit=9, lemma="рисовый"), data)
        self.assertFalse(any(data["comparative"].values()))
        self.assertFalse(any(data["superlative"].values()))
        self.assertIsNone(data["short_forms"])
        self.assertEqual("рисовую", data["declension"]["f"]["acc"])
        self.assertEqual("explicit", overlay(data, {"short_forms": {"m": "explicit"}})["short_forms"]["m"])
