"""Run from repo root with python -m unittest discover -s pipeline/scripts/tests -v."""

import asyncio
import gzip
import json
import sqlite3
import unittest
from contextlib import closing
from copy import deepcopy
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from pipeline.scripts import build_sqlite as database
from pipeline.scripts import enrich_morphology as morph
from pipeline.scripts import generate_audio as audio
from pipeline.scripts import link_units as linker
from pipeline.scripts import slice_official_audio as slicer
from pipeline.scripts import validate_exam_drills as drills_mod
from pipeline.scripts import validate_grammar_guides as grammar_mod
from pipeline.scripts import validate_unit as units

FIXTURE = Path(__file__).parent / "fixtures/unit_01.json"


def sample():
    return units.read_json(FIXTURE)


def processed():
    return morph.enrich_units([sample()])[0]


class MorphologyTests(unittest.TestCase):
    def test_preserves_raw_notes_and_fills_audio_paths(self):
        raw = sample()
        raw["words"][0]["morphology"]["verb"]["present_or_future"] = {"sg1": "чита́ю"}
        before = deepcopy(raw)
        result = morph.enrich_units([raw])[0]
        self.assertEqual(before, raw)
        for source, word in zip(raw["words"], result["words"]):
            self.assertFalse(word["morphology_verified"])
            for key in ("id", "lemma", "lemma_stressed", "meaning_zh", "textbook_note"):
                self.assertEqual(source[key], word[key])
            for kind, item in units.audio_records(word):
                self.assertEqual(item["audio_path"], f"audio/{kind}/{item['id']}.mp3")
        verb = result["words"][0]["morphology"]["verb"]
        self.assertEqual(verb["present_or_future"]["sg1"], "чита́ю")
        self.assertEqual(verb["government"], raw["words"][0]["morphology"]["verb"]["government"])
        self.assertEqual(verb["aspect_pair"], "прочита́ть")
        self.assertEqual(result, morph.enrich_units([result])[0])

    def test_verb_paradigm_and_pair(self):
        verb = processed()["words"][0]["morphology"]["verb"]
        self.assertEqual(verb["aspect"], "impf")
        self.assertEqual(verb["conjugation_type"], "I")
        self.assertEqual(list(verb["present_or_future"].values()),
                         "читаю читаешь читает читаем читаете читают".split())
        self.assertEqual(list(verb["past"].values()), "читал читала читало читали".split())
        self.assertEqual(verb["imperative"], {"sg": "читай", "pl": "читайте"})
        parts = verb["participles"]
        self.assertEqual(parts["active_present"], "читающий")
        self.assertEqual(parts["active_past"], "читавший")
        self.assertEqual(parts["passive_present"], "читаемый")
        self.assertEqual(parts["passive_past"], "читанный")
        self.assertEqual(parts["passive_past_short"]["f"], "читана")
        self.assertEqual(verb["gerunds"], {"impf": "читая", "pf": "прочитав"})

    def test_perfective_and_missing_forms(self):
        perfective = morph.verb("прочитать", {"aspect_pair": "чита́ть"})
        self.assertEqual(perfective["aspect"], "pf")
        self.assertEqual(perfective["present_or_future"]["pl3"], "прочитают")
        self.assertEqual(perfective["imperative"]["pl"], "прочитайте")
        self.assertIsNone(perfective["participles"]["active_present"])
        self.assertEqual(perfective["gerunds"]["impf"], "читая")
        self.assertIsNone(morph.verb("читать", {})["gerunds"]["pf"])
        self.assertEqual(morph.verb("говорить", {})["conjugation_type"], "II")
        reflexive = morph.verb("улыбаться", {})
        self.assertIsNone(reflexive["participles"]["passive_past_short"])
        self.assertEqual(reflexive["gerunds"]["impf"], "улыбаясь")

    def test_noun_paradigms(self):
        noun = processed()["words"][1]["morphology"]["noun"]
        self.assertEqual((noun["gender"], noun["animacy"]), ("f", "inanimate"))
        self.assertEqual(list(noun["singular"].values()), "кни́га книги книге книгу книгой книге".split())
        self.assertEqual(list(noun["plural"].values()), "книги книг книгам книги книгами книгах".split())
        self.assertEqual(morph.noun("друг", {})["plural"]["acc"], "друзей")
        self.assertTrue(morph.noun("пальто", {})["indeclinable"])
        for headword in ("волосы", "ресницы", "усы"):
            plural = morph.noun(headword, {"gender": "pl"})
            self.assertEqual(plural["gender"], "pl")
            self.assertEqual(plural["plural"]["nom"], headword)
            self.assertTrue(plural["singular"]["nom"])
        self.assertIsNone(morph.noun("ножницы", {})["singular"])
        self.assertEqual(morph.noun("ножницы", {})["gender"], "pl")

    def test_adjective_and_adverb(self):
        words = processed()["words"]
        adj = words[2]["morphology"]["adj"]
        for key in ("m", "f", "n", "pl"):
            self.assertEqual(set(adj["declension"][key]), set(morph.CASES))
            self.assertTrue(all(adj["declension"][key].values()))
            self.assertTrue(adj["short_forms"][key])
        self.assertEqual(adj["declension"]["f"]["acc"], "бы́струю")
        self.assertEqual(adj["declension"]["pl"]["acc"], "бы́стрые")
        self.assertEqual(adj["comparative"]["simple"], "быстрее")
        self.assertEqual(adj["superlative"]["simple"], "быстрейший")
        self.assertEqual(adj["superlative"]["compound"], "са́мый бы́стрый")
        adv = words[3]["morphology"]["adv"]
        self.assertEqual(adv["comparative"], {"simple": "быстрее", "compound": "бо́лее бы́стро"})
        self.assertIsNone(adv["superlative"]["simple"])
        self.assertEqual(adv["superlative"]["compound"], "наибо́лее бы́стро")
        self.assertEqual(morph.adverb("строго", "стро́го")["superlative"]["simple"], "строжайше")
        self.assertIsNone(morph.adverb("всегда", "всегда́")["comparative"]["compound"])
        self.assertEqual(morph.adjective("хороший", "хоро́ший")["superlative"]["simple"], "лучший")

    def test_no_fabricated_paradigm_or_false_verification(self):
        raw = sample()
        raw["words"][1].update(lemma="жжжж", lemma_stressed="жжжж", morphology_verified=True)
        raw["words"][3].update(pos="other")
        with patch("sys.stderr"):
            result = morph.enrich_units([raw])[0]
        self.assertIsNone(result["words"][1]["morphology"])
        self.assertFalse(result["words"][1]["morphology_verified"])
        self.assertIsNone(result["words"][3]["morphology"])

    def test_offline_stress_and_case_disambiguation(self):
        raw = sample()
        raw["words"][1].update(lemma="окно", lemma_stressed="окно́")
        with TemporaryDirectory() as folder:
            root = Path(folder)
            with gzip.open(root / "ru-stress-dict.gz", "wt", encoding="utf-8") as f:
                f.write("читаю\t4\nокна\t1\nокно\t1\n")
            (root / "ru-class-a.tsv").write_text("окна\t4\t1\n", encoding="utf-8")
            words = morph.enrich_units([raw], root)[0]["words"]
        self.assertEqual(words[0]["morphology"]["verb"]["present_or_future"]["sg1"], "чита́ю")
        noun = words[1]["morphology"]["noun"]
        self.assertEqual(noun["singular"]["nom"], "окно́")
        self.assertEqual(noun["singular"]["gen"], "окна́")
        self.assertEqual(noun["plural"]["acc"], "о́кна")
        self.assertEqual(noun["plural"]["nom"], "о́кна")


class ValidationTests(unittest.TestCase):
    def test_raw_notes_are_only_allowed_during_enrichment(self):
        with self.assertRaisesRegex(ValueError, "required"):
            units.validate_units([sample()])
        unit = processed()
        unit["words"][0]["typo"] = 1
        with self.assertRaisesRegex(ValueError, "typo"):
            units.validate_units([unit])

    def test_invalid_stresses_and_inconsistent_lemma(self):
        for text in ("читать", "ч́итать", "́читать", "чи́та́ть", "чита́́ть", "читАть",
                     "чита'ть", "чита\x60ть", "чита̀ть", "зелё́ный", "зе́лёный"):
            with self.subTest(text=text):
                self.assertIsNotNone(units.stress_error(text))
        for text in ("Зелёный", "Он чита́ет.", "кни́га", "всё", "Её зову́т"):
            self.assertIsNone(units.stress_error(text))
        with self.assertRaisesRegex(ValueError, "does not match"):
            unit = processed()
            unit["words"][0]["lemma"] = "писать"
            units.validate_units([unit])

    def test_stress_in_nested_fields(self):
        unit = processed()
        with self.assertRaisesRegex(ValueError, "missing U\\+0301"):
            units.validate_units([unit], strict_stress=True)
        verb = unit["words"][0]
        verb["examples"][0]["ru_stressed"] = "Ты читаешь?"
        verb["phrases"][0]["ru_stressed"] = "ч́итать"
        verb["morphology"]["verb"]["past"]["m"] = "чи́та́л"
        with self.assertRaises(ValueError) as error:
            units.validate_units([unit])
        for field in ("examples", "phrases", "past.m"):
            self.assertIn(field, str(error.exception))

    def test_review_report(self):
        unit = processed()
        unit["words"][1]["morphology"] = None
        report = units.review_report([unit])
        self.assertIn("4 词未核验", report)
        self.assertIn("present_or_future.sg1 читаю", report)
        self.assertIn("u01_kniga_noun | 待核 | — | noun", report)

    def test_id_and_reference_checks(self):
        unit = processed()
        for key, value, message in (
            ("id", unit["words"][0]["id"], "duplicate word_id"),
            ("unit", 2, "expected unit"), ("id", "u02_book", "prefix"),
            ("audio_path", "audio/../bad", "audio_path"), ("pos", "adj", "morphology"),
        ):
            with self.subTest(key=key):
                changed = deepcopy(unit)
                changed["words"][1][key] = value
                with self.assertRaisesRegex(ValueError, message):
                    units.validate_units([changed])
        with self.assertRaisesRegex(ValueError, "duplicate word_id"):
            units.validate_units([unit, unit])
        unit["words"][1]["examples"][0]["speaker_gender"] = "f"
        with self.assertRaisesRegex(ValueError, "conflicting example_id"):
            units.validate_units([unit])


class AudioTests(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.source = Path(directory.name) / "audio"
        self.assets = Path(directory.name) / "assets"
        self.unit = processed()

    def generate(self, **options):
        return asyncio.run(audio.generate([self.unit], self.source, self.assets, **options))

    def test_voices_shared_dialogue_cache_and_resync(self):
        calls = []

        class FakeTTS:
            def __init__(self, text, voice):
                calls.append((text, voice))
                self.text = text

            async def save(self, path):
                Path(path).write_bytes(self.text.encode())

        with patch.object(audio.edge_tts, "Communicate", FakeTTS):
            self.assertEqual(self.generate(), (7, 7))
            self.assertEqual([text for text, voice in calls if voice == "ru-RU-DmitryNeural"],
                             ["Я читаю книгу."])
            self.assertEqual(sum(voice == "ru-RU-SvetlanaNeural" for _, voice in calls), 6)
            self.assertIn(("читать книгу", "ru-RU-SvetlanaNeural"), calls)
            target = self.assets / "audio/examples/u01_line_2.mp3"
            target.unlink()
            self.assertEqual(self.generate(), (0, 7))
            self.assertEqual(len(calls), 7)
            for src in self.source.rglob("*.mp3"):
                copy = self.assets / "audio" / src.relative_to(self.source)
                self.assertEqual(src.read_bytes(), copy.read_bytes())
            # Official WAV markers must be protected even when force=True
            official_mp3 = self.source / "words/u01_chitat_verb.mp3"
            official_mp3.write_bytes(b"OFFICIAL_STUDIO_CLIP")
            official_mp3.with_suffix(".official.json").write_text('{"source":"official_wav"}', encoding="utf-8")
            self.unit["words"][0]["examples"][0]["speaker_gender"] = "m"
            self.assertEqual(self.generate(), (1, 7))
            self.assertEqual(calls[-1][1], "ru-RU-DmitryNeural")
            self.assertEqual(self.generate(force=True), (6, 7))
            self.assertEqual(official_mp3.read_bytes(), b"OFFICIAL_STUDIO_CLIP")
            self.assertEqual((self.assets / "audio/words/u01_chitat_verb.mp3").read_bytes(), b"OFFICIAL_STUDIO_CLIP")

    def test_vocab_audio_matcher_skips_header_and_aligns_without_shift(self):
        words = [
            {"id": "u01_vneshnost_noun", "lemma": "внешность"},
            {"id": "u01_rost_noun", "lemma": "рост"},
            {"id": "u01_pravilnyi_adj", "lemma": "правильный"},
        ]
        matched = set()
        self.assertEqual(slicer.match_vocab_segment("Новые слова!", words, matched, is_first_segment=True)[0], None)
        self.assertEqual(slicer.match_vocab_segment("НОБЫЕ СЛОВА", words, matched, is_first_segment=True)[0], None)
        w1, s1 = slicer.match_vocab_segment("внешность.", words, matched)
        self.assertEqual(w1["id"], "u01_vneshnost_noun")
        self.assertGreaterEqual(s1, 0.99)
        matched.add(w1["id"])
        w2, _ = slicer.match_vocab_segment("рост.", words, matched)
        self.assertEqual(w2["id"], "u01_rost_noun")
        matched.add(w2["id"])
        w3, _ = slicer.match_vocab_segment("правильных.", words, matched)
        self.assertEqual(w3["id"], "u01_pravilnyi_adj")

    def test_gender_in_narration_and_unmarked_dialogue(self):
        for word in self.unit["words"]:
            for line in word["examples"]:
                if line["id"] == "u01_line_2":
                    line["source"] = "text"
                else:
                    line["speaker_gender"] = None
        jobs = audio.audio_jobs([self.unit])
        self.assertEqual(jobs["audio/examples/u01_line_2.mp3"][1], "ru-RU-DmitryNeural")
        self.assertEqual(jobs["audio/examples/u01_line_1.mp3"][1], "ru-RU-SvetlanaNeural")

    def test_interrupted_audio_keeps_previous_file(self):
        self.unit["words"] = self.unit["words"][-1:]
        clip = self.source / "words/u01_bystro_adv.mp3"
        clip.parent.mkdir(parents=True)
        clip.write_bytes(b"previous")

        async def broken(path):
            Path(path).write_bytes(b"partial")
            raise OSError("interrupted")

        with patch.object(audio.edge_tts, "Communicate") as tts:
            tts.return_value.save = broken
            with self.assertRaisesRegex(RuntimeError, "interrupted"):
                self.generate()
        self.assertEqual(clip.read_bytes(), b"previous")
        self.assertEqual(list(self.source.rglob("*.mp3")), [clip])
        self.assertFalse(self.assets.exists())


class DatabaseTests(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.db = Path(directory.name) / "vostok_ru3.db"
        self.unit = processed()

    def test_contract_fts_and_example_links(self):
        database.build_database([self.unit], self.db)
        docs = (units.ROOT / "docs/SCHEMA.md").read_text(encoding="utf-8")
        fence = "```"
        sql = docs.split(fence + "sql", 1)[1].split(fence, 1)[0]
        with closing(sqlite3.connect(":memory:")) as reference, closing(sqlite3.connect(self.db)) as db:
            reference.executescript(sql)
            query = "SELECT type, name, sql FROM sqlite_master ORDER BY name"
            self.assertEqual(db.execute(query).fetchall(), reference.execute(query).fetchall())
            self.assertEqual(db.execute("PRAGMA integrity_check").fetchone(), ("ok",))
            self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
            self.assertEqual(db.execute("SELECT * FROM units").fetchone(),
                             (1, "Чте́ние", "阅读（测试样本）", 1, 3, 4))
            for table, total in (("words", 4), ("phrases", 1), ("fts_words", 4),
                                 ("examples", 2), ("word_examples", 3)):
                self.assertEqual(db.execute(f"SELECT count(*) FROM {table}").fetchone()[0], total)
            for search in ("ЧИТАТЬ", "阅读"):
                rows = db.execute("SELECT word_id FROM fts_words WHERE fts_words MATCH ?", (search,))
                self.assertEqual(rows.fetchall(), [("u01_chitat_verb",)])
            contents = db.execute("SELECT morphology_json FROM words WHERE pos='verb'").fetchone()[0]
            self.assertEqual(json.loads(contents), self.unit["words"][0]["morphology"])
            self.assertEqual(db.execute("SELECT audio_path FROM phrases").fetchone(),
                             ("audio/phrases/u01_read_book.mp3",))

    def test_multiple_units_null_morphology_rebuild(self):
        second = deepcopy(self.unit)
        second["unit_number"] = 2
        second["words"] = second["words"][-1:]
        second["words"][0].update(id="u02_other", unit=2, morphology=None, pos="other", audio_path=None)
        for _ in range(2):
            database.build_database([self.unit, second], self.db)
        with closing(sqlite3.connect(self.db)) as db:
            self.assertEqual(db.execute("SELECT count(*) FROM fts_words").fetchone(), (5,))
            self.assertEqual(db.execute("SELECT morphology_json FROM words WHERE unit=2").fetchone(),
                             (None,))

    def test_bad_input_or_failed_insert_leaves_old_database(self):
        self.db.write_bytes(b"old")
        for batch in ([], [self.unit, self.unit]):
            with self.assertRaises(ValueError):
                database.build_database(batch, self.db)
        with patch.object(database, "insert_lesson", side_effect=sqlite3.OperationalError):
            with self.assertRaises(sqlite3.OperationalError):
                database.build_database([self.unit], self.db)
        self.assertEqual(self.db.read_bytes(), b"old")
        self.assertEqual(list(self.db.parent.iterdir()), [self.db])


class ExamDrillsAndLinkingTests(unittest.TestCase):
    def test_validate_exam_drills_and_cross_unit_links(self):
        u1 = processed()
        u2 = deepcopy(u1)
        u2["unit_number"] = 2
        u2["words"] = [
            {
                "id": "u02_prochitat_verb",
                "unit": 2,
                "lemma": "прочитать",
                "lemma_stressed": "прочита\u0301ть",
                "pos": "verb",
                "meaning_zh": "读完",
                "textbook_note": "сов.",
                "audio_path": "audio/words/u02_prochitat_verb.mp3",
                "morphology_verified": False,
                "morphology": {
                    "verb": {
                        "aspect": "pf",
                        "aspect_pair": "чита\u0301ть",
                        "government": [],
                        "conjugation_type": "I",
                        "present_or_future": {
                            "sg1": "прочита\u0301ю", "sg2": "прочита\u0301ешь", "sg3": "прочита\u0301ет",
                            "pl1": "прочита\u0301ем", "pl2": "прочита\u0301ете", "pl3": "прочита\u0301ют",
                        },
                        "past": {"m": "прочита\u0301л", "f": "прочита\u0301ла", "n": "прочита\u0301ло", "pl": "прочита\u0301ли"},
                        "imperative": {"sg": "прочита\u0301й", "pl": "прочита\u0301йте"},
                        "participles": {
                            "active_present": None, "active_past": "прочита\u0301вший",
                            "passive_present": None, "passive_past": "прочи\u0301танный",
                            "passive_past_short": {"m": "прочи\u0301тан", "f": "прочи\u0301тана", "n": "прочи\u0301тано", "pl": "прочи\u0301таны"},
                        },
                        "gerunds": {"impf": "чита\u0301я", "pf": "прочита\u0301в"},
                    }
                },
                "phrases": [],
                "examples": [
                    {
                        "id": "u02_ex_read",
                        "ru_stressed": "Я бы\u0301стро прочита\u0301л э\u0301ту кни\u0301гу.",
                        "zh": "我很快读完了这本书。",
                        "source": "exercise",
                        "speaker_gender": None,
                        "page_num": 25,
                        "audio_path": "audio/examples/u02_ex_read.mp3",
                    }
                ],
            }
        ]
        batch = {
            "unit_number": 1,
            "drills": [
                {
                    "id": "u01_sb_01",
                    "unit": 1,
                    "drill_type": "sentence_builder",
                    "section": "grammar",
                    "page_num": 21,
                    "title": "连词成句 1",
                    "prompt_text": "Мы, чита́ть, э́тот, книга",
                    "answer_ru_stressed": "Мы чита\u0301ем э\u0301ту кни\u0301гу.",
                    "answer_zh": "我们在读这本书。",
                    "grammar_note": "第四格直接宾语",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": None,
                },
                {
                    "id": "u01_pt_001",
                    "unit": 1,
                    "drill_type": "phrase_translation",
                    "section": "lexics",
                    "page_num": None,
                    "title": "积极短语翻译 1",
                    "prompt_text": "读书",
                    "answer_ru_stressed": "чита\u0301ть кни\u0301гу",
                    "answer_zh": "读书",
                    "grammar_note": "积极短语",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": "audio/phrases/u01_read_book.mp3",
                },
                {
                    "id": "u01_fb_001",
                    "unit": 1,
                    "drill_type": "fill_blank",
                    "section": "grammar",
                    "page_num": 18,
                    "title": "填空 1",
                    "prompt_text": "Мы ___ (чита\u0301ть) кни\u0301гу.",
                    "answer_ru_stressed": "Мы чита\u0301ем кни\u0301гу.",
                    "answer_zh": "我们在读书。",
                    "grammar_note": "现在时变位",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": None,
                },
                {
                    "id": "u01_sm_001",
                    "unit": 1,
                    "drill_type": "sentence_making",
                    "section": "lexics",
                    "page_num": 10,
                    "title": "词汇详解造句：чита\u0301ть",
                    "prompt_text": "请用 чита\u0301ть（阅读）造句",
                    "answer_ru_stressed": "Я чита\u0301ю интере\u0301сную кни\u0301гу.",
                    "answer_zh": "我在读一本有趣的书。",
                    "grammar_note": "чита\u0301ть что",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": None,
                },
                {
                    "id": "u01_rz_001",
                    "unit": 1,
                    "drill_type": "ru_to_zh",
                    "section": "text",
                    "page_num": 6,
                    "title": "课文俄译汉 1",
                    "prompt_text": "Он чита\u0301ет кни\u0301гу.",
                    "answer_ru_stressed": "Он чита\u0301ет кни\u0301гу.",
                    "answer_zh": "他在读书。",
                    "grammar_note": "课文例句",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": "audio/examples/u01_line_2.mp3",
                },
                {
                    "id": "u01_tr_001",
                    "unit": 1,
                    "drill_type": "zh_to_ru",
                    "section": "grammar",
                    "page_num": 22,
                    "title": "汉译俄 1",
                    "prompt_text": "我们在读书。",
                    "answer_ru_stressed": "Мы чита\u0301ем кни\u0301гу.",
                    "answer_zh": "我们在读书。",
                    "grammar_note": "直译",
                    "linked_word_ids": ["u01_chitat_verb"],
                    "audio_path": None,
                },
            ],
        }
        drills_mod.validate_drills_batch([batch])
        drill_jobs = audio.audio_jobs([u1], [batch])
        self.assertIn("audio/drills/u01_sb_01.mp3", drill_jobs)
        self.assertIn("audio/drills/u01_fb_001.mp3", drill_jobs)
        self.assertNotIn("audio/drills/u01_pt_001.mp3", drill_jobs)
        self.assertNotIn("audio/drills/u01_rz_001.mp3", drill_jobs)
        u2["words"].append({
            "id": "u02_listat_verb", "unit": 2, "lemma": "листать", "lemma_stressed": "листа\u0301ть",
            "pos": "verb", "meaning_zh": "翻阅", "textbook_note": None,
            "audio_path": "audio/words/u02_listat_verb.mp3", "morphology_verified": False,
            "morphology": None, "phrases": [], "examples": [],
        })
        u2["words"].append({
            "id": "u02_molchat_verb", "unit": 2, "lemma": "молчать", "lemma_stressed": "молча\u0301ть",
            "pos": "verb", "meaning_zh": "不读", "textbook_note": None,
            "audio_path": "audio/words/u02_molchat_verb.mp3", "morphology_verified": False,
            "morphology": None, "phrases": [], "examples": [],
        })
        u2["words"].append({
            "id": "u02_nechitat_verb", "unit": 2, "lemma": "нечитать", "lemma_stressed": "нечита\u0301ть",
            "pos": "verb", "meaning_zh": "不读书", "textbook_note": None,
            "audio_path": "audio/words/u02_nechitat_verb.mp3", "morphology_verified": False,
            "morphology": None, "phrases": [], "examples": [],
        })
        u2["words"].append({
            "id": "u02_chitat_syn_verb", "unit": 2, "lemma": "почитывать", "lemma_stressed": "почи\u0301тывать",
            "pos": "verb", "meaning_zh": "阅读", "textbook_note": None,
            "audio_path": "audio/words/u02_chitat_syn_verb.mp3", "morphology_verified": False,
            "morphology": None, "phrases": [], "examples": [],
        })
        links = linker.build_cross_unit_links([u1, u2], [batch])
        rel_pairs = {(r["source_word_id"], r["target_word_id"], r["relation_type"]) for r in links["word_relations"]}
        self.assertIn(("u01_chitat_verb", "u02_prochitat_verb", "aspect_pair"), rel_pairs)
        self.assertIn(("u01_chitat_verb", "u02_chitat_syn_verb", "synonym"), rel_pairs)
        self.assertIn(("u01_chitat_verb", "u02_nechitat_verb", "antonym"), rel_pairs)
        self.assertIn(("u02_listat_verb", "u01_chitat_verb", "lookalike"), rel_pairs)
        self.assertIn(("u01_kniga_noun", "u02_ex_read"), links["cross_word_examples"])
        self.assertIn("u01_kniga_noun", links["drill_word_links"]["u01_sb_01"])

        grammar_batch = {
            "unit_number": 1,
            "topics": [
                {
                    "id": "u01_g01",
                    "unit": 1,
                    "title": "时间从句（1）",
                    "textbook_pages": "pp. 19-22",
                    "huang_ying_ref": "第14章 p. 380",
                    "summary_md": "когда + 未完成体表示同时，+ 完成体表示先后。",
                    "key_rules": ["когда + несов.：正在……时", "когда + сов.：在……之后"],
                    "examples": [{"ru_stressed": "Когда\u0301 ма\u0301ма гото\u0301вила обе\u0301д, я помога\u0301л.", "zh": "妈妈做饭时我在帮忙。", "note": "同时进行"}],
                    "related_units": [5, 6],
                }
            ],
        }
        grammar_mod.validate_grammar_batches([grammar_batch])

        with TemporaryDirectory() as tmp:
            db_path = Path(tmp) / "vostok_ru3.db"
            database.build_database([u1, u2], db_path, drill_batches=[batch], links=links, grammar_batches=[grammar_batch])
            with closing(sqlite3.connect(db_path)) as db:
                self.assertEqual(db.execute("SELECT COUNT(*) FROM exam_drills").fetchone()[0], 6)
                self.assertEqual(db.execute("SELECT COUNT(*) FROM grammar_guides").fetchone()[0], 1)
                self.assertGreaterEqual(db.execute("SELECT COUNT(*) FROM word_relations").fetchone()[0], 2)


if __name__ == "__main__":
    unittest.main()
