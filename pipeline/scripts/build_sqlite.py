"""Compile all validated lesson files, exam drills, and cross-unit links into vostok_ru3.db."""

from __future__ import annotations

import argparse
import json
import sqlite3
from contextlib import closing
from pathlib import Path

if __package__:
    from . import validate_exam_drills as drills_mod
    from . import validate_grammar_guides as grammar_mod
    from . import validate_unit as units
else:
    import validate_exam_drills as drills_mod
    import validate_grammar_guides as grammar_mod
    import validate_unit as units

# docs/TEXTBOOK_MAP.md gives PDF = printed page + 9.
PDF_OFFSET = 9

# Kept separate from the Room progress schema. Tests compare sqlite_master
# against the first SQL block of docs/SCHEMA.md to detect contract changes.
DDL = """
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS units (
    unit_number     INTEGER PRIMARY KEY,
    title_ru        TEXT NOT NULL,
    title_zh        TEXT NOT NULL,
    book_page_start INTEGER,
    book_page_end   INTEGER,
    word_count      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS words (
    id                  TEXT PRIMARY KEY,
    unit                INTEGER NOT NULL REFERENCES units(unit_number),
    lemma               TEXT NOT NULL,
    lemma_stressed      TEXT NOT NULL,
    pos                 TEXT NOT NULL,
    meaning_zh          TEXT NOT NULL,
    textbook_note       TEXT,
    audio_path          TEXT,
    morphology_verified INTEGER NOT NULL DEFAULT 0,
    morphology_json     TEXT -- JSON string matching schema/unit_vocab.schema.json word.morphology
);

CREATE INDEX IF NOT EXISTS idx_words_unit ON words(unit);
CREATE INDEX IF NOT EXISTS idx_words_lemma ON words(lemma);
CREATE INDEX IF NOT EXISTS idx_words_pos ON words(pos);

CREATE TABLE IF NOT EXISTS phrases (
    id          TEXT PRIMARY KEY,
    word_id     TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    ru_stressed TEXT NOT NULL,
    zh          TEXT NOT NULL,
    audio_path  TEXT,
    source      TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_phrases_word_id ON phrases(word_id);

CREATE TABLE IF NOT EXISTS examples (
    id             TEXT PRIMARY KEY,
    unit           INTEGER NOT NULL REFERENCES units(unit_number),
    ru_stressed    TEXT NOT NULL,
    zh             TEXT NOT NULL,
    source         TEXT NOT NULL, -- 'dialogue' | 'text' | 'exercise' | 'wordlist'
    speaker_gender TEXT,          -- 'f' | 'm' | NULL
    page_num       INTEGER,
    audio_path     TEXT
);

CREATE TABLE IF NOT EXISTS word_examples (
    word_id    TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    example_id TEXT NOT NULL REFERENCES examples(id) ON DELETE CASCADE,
    PRIMARY KEY (word_id, example_id)
);

CREATE VIRTUAL TABLE IF NOT EXISTS fts_words USING fts5(
    word_id UNINDEXED,
    lemma,
    meaning_zh,
    tokenize = 'unicode61'
);

CREATE TABLE IF NOT EXISTS exam_drills (
    id                   TEXT PRIMARY KEY,
    unit                 INTEGER NOT NULL REFERENCES units(unit_number),
    drill_type           TEXT NOT NULL, -- 'phrase_translation' | 'fill_blank' | 'sentence_making' | 'sentence_builder' | 'ru_to_zh' | 'zh_to_ru'
    section              TEXT NOT NULL, -- 'lexics' | 'grammar' | 'text'
    page_num             INTEGER,
    title                TEXT NOT NULL,
    prompt_text          TEXT NOT NULL,
    answer_ru_stressed   TEXT NOT NULL,
    answer_zh            TEXT NOT NULL,
    grammar_note         TEXT,
    linked_word_ids_json TEXT NOT NULL DEFAULT '[]',
    audio_path           TEXT
);

CREATE INDEX IF NOT EXISTS idx_exam_drills_unit_type ON exam_drills(unit, drill_type);

CREATE TABLE IF NOT EXISTS word_relations (
    source_word_id TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    target_word_id TEXT NOT NULL REFERENCES words(id) ON DELETE CASCADE,
    relation_type  TEXT NOT NULL, -- 'aspect_pair' | 'same_root' | 'topic_link' | 'grammar_chain' | 'synonym' | 'near_synonym' | 'antonym' | 'lookalike'
    note_zh        TEXT NOT NULL,
    PRIMARY KEY (source_word_id, target_word_id, relation_type)
);

CREATE INDEX IF NOT EXISTS idx_word_relations_source ON word_relations(source_word_id);

CREATE TABLE IF NOT EXISTS grammar_guides (
    id                 TEXT PRIMARY KEY,
    unit               INTEGER NOT NULL REFERENCES units(unit_number),
    title              TEXT NOT NULL,
    textbook_pages     TEXT NOT NULL,
    huang_ying_ref     TEXT NOT NULL,
    summary_md         TEXT NOT NULL,
    key_rules_json     TEXT NOT NULL DEFAULT '[]',
    examples_json      TEXT NOT NULL DEFAULT '[]',
    related_units_json TEXT NOT NULL DEFAULT '[]'
);

CREATE INDEX IF NOT EXISTS idx_grammar_guides_unit ON grammar_guides(unit);
"""


def insert_lesson(db, lesson):
    number = lesson["unit_number"]
    pages = [p - PDF_OFFSET for p in lesson["source_pdf_pages"] if p > PDF_OFFSET]
    db.execute(
        "INSERT INTO units VALUES (?,?,?,?,?,?)",
        (number, lesson["unit_title_ru"], lesson["unit_title_zh"],
         min(pages, default=None), max(pages, default=None), len(lesson["words"])),
    )
    examples = set()
    for word in lesson["words"]:
        wid = word["id"]
        data = word["morphology"]
        payload = None if data is None else json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        db.execute(
            """INSERT INTO words VALUES (:id, :unit, :lemma, :lemma_stressed, :pos,
                   :meaning_zh, :textbook_note, :audio_path, :morphology_verified, :payload)""",
            {**word, "payload": payload},
        )
        db.execute("INSERT INTO fts_words VALUES (:id, :lemma, :meaning_zh)", word)
        for phrase in word["phrases"]:
            db.execute(
                "INSERT INTO phrases VALUES (:id, :wid, :ru_stressed, :zh, :audio_path, :source)",
                {**phrase, "wid": wid},
            )
        for example in word["examples"]:
            eid = example["id"]
            if eid not in examples:
                db.execute(
                    """INSERT INTO examples VALUES (:id, :unit, :ru_stressed, :zh,
                           :source, :speaker_gender, :page_num, :audio_path)""",
                    {**example, "unit": number},
                )
                examples.add(eid)
            db.execute("INSERT OR IGNORE INTO word_examples VALUES (?,?)", (wid, eid))


def insert_drills_and_links(db, drill_batches, links):
    drill_links = (links or {}).get("drill_word_links", {})
    for batch in drill_batches or []:
        for drill in batch["drills"]:
            did = drill["id"]
            linked = drill_links.get(did, drill.get("linked_word_ids", []))
            audio = drill.get("audio_path") or drills_mod.drill_audio_path(drill)
            db.execute(
                "INSERT INTO exam_drills VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                (
                    did,
                    drill["unit"],
                    drill["drill_type"],
                    drill["section"],
                    drill["page_num"],
                    drill["title"],
                    drill["prompt_text"],
                    drill["answer_ru_stressed"],
                    drill["answer_zh"],
                    drill["grammar_note"],
                    json.dumps(linked, ensure_ascii=False),
                    audio,
                ),
            )
    if links:
        for rel in links.get("word_relations", []):
            db.execute(
                "INSERT OR IGNORE INTO word_relations VALUES (?,?,?,?)",
                (rel["source_word_id"], rel["target_word_id"], rel["relation_type"], rel["note_zh"]),
            )
        for wid, eid in links.get("cross_word_examples", []):
            db.execute("INSERT OR IGNORE INTO word_examples VALUES (?,?)", (wid, eid))


def insert_grammar_guides(db, grammar_batches):
    for batch in grammar_batches or []:
        for topic in batch["topics"]:
            db.execute(
                "INSERT INTO grammar_guides VALUES (?,?,?,?,?,?,?,?,?)",
                (
                    topic["id"],
                    topic["unit"],
                    topic["title"],
                    topic["textbook_pages"],
                    topic["huang_ying_ref"],
                    topic["summary_md"],
                    json.dumps(topic["key_rules"], ensure_ascii=False),
                    json.dumps(topic["examples"], ensure_ascii=False),
                    json.dumps(topic["related_units"], ensure_ascii=False),
                ),
            )


def build_database(lessons, output: Path, *, drill_batches=None, links=None, grammar_batches=None):
    if not lessons:
        raise ValueError("no units to package")
    units.validate_units(lessons)
    if drill_batches:
        drills_mod.validate_drills_batch(drill_batches)
    if grammar_batches:
        grammar_mod.validate_grammar_batches(grammar_batches)
    with units.atomic_output(output) as temp:
        with closing(sqlite3.connect(temp)) as db, db:
            db.executescript(DDL)
            for lesson in lessons:
                insert_lesson(db, lesson)
            insert_drills_and_links(db, drill_batches, links)
            insert_grammar_guides(db, grammar_batches)
            if db.execute("PRAGMA foreign_key_check").fetchall():
                raise ValueError("foreign key check failed")
            if db.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                raise ValueError("database integrity check failed")
            db.execute("INSERT INTO fts_words(fts_words) VALUES ('integrity-check')")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input-dir", type=Path, default=units.PATHS["processed_dir"])
    parser.add_argument("--drills-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--grammar-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--links-file", type=Path,
                        default=units.PATHS["processed_dir"] / "cross_unit_links.json")
    parser.add_argument("--output", type=Path,
                        default=units.PATHS["android_assets_dir"] / "vostok_ru3.db")
    args = parser.parse_args()
    try:
        files = sorted(args.input_dir.glob("unit_*.json"))
        lessons = [units.read_json(path) for path in files]
        drill_files = sorted(args.drills_dir.glob("exam_unit_*.json"))
        drill_batches = [units.read_json(p) for p in drill_files] if drill_files else None
        grammar_files = sorted(args.grammar_dir.glob("grammar_unit_*.json"))
        grammar_batches = [units.read_json(p) for p in grammar_files] if grammar_files else None
        links = units.read_json(args.links_file) if args.links_file.is_file() else None
        build_database(
            lessons,
            args.output,
            drill_batches=drill_batches,
            links=links,
            grammar_batches=grammar_batches,
        )
    except (OSError, ValueError, sqlite3.Error) as exc:
        parser.exit(1, f"{exc}\n")
    drill_total = sum(len(b["drills"]) for b in (drill_batches or []))
    grammar_total = sum(len(b["topics"]) for b in (grammar_batches or []))
    rel_total = len((links or {}).get("word_relations", []))
    print(f"Built {args.output} from {len(lessons)} unit(s), {drill_total} drill(s), {grammar_total} grammar topic(s), {rel_total} link(s)")


if __name__ == "__main__":
    main()
