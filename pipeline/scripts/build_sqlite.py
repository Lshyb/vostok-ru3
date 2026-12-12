"""Compile all validated lesson files into the replaceable read-only asset database."""

from __future__ import annotations

import argparse
import json
import sqlite3
from contextlib import closing
from pathlib import Path

if __package__:
    from . import validate_unit as units
else:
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


def build_database(lessons, output: Path):
    if not lessons:
        raise ValueError("no units to package")
    units.validate_units(lessons)
    with units.atomic_output(output) as temp:
        with closing(sqlite3.connect(temp)) as db, db:
            db.executescript(DDL)
            for lesson in lessons:
                insert_lesson(db, lesson)
            if db.execute("PRAGMA foreign_key_check").fetchall():
                raise ValueError("foreign key check failed")
            if db.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
                raise ValueError("database integrity check failed")
            db.execute("INSERT INTO fts_words(fts_words) VALUES ('integrity-check')")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input-dir", type=Path, default=units.PATHS["processed_dir"])
    parser.add_argument("--output", type=Path,
                        default=units.PATHS["android_assets_dir"] / "vostok_ru3.db")
    args = parser.parse_args()
    try:
        files = sorted(args.input_dir.glob("unit_*.json"))
        lessons = [units.read_json(path) for path in files]
        build_database(lessons, args.output)
    except (OSError, ValueError, sqlite3.Error) as exc:
        parser.exit(1, f"{exc}\n")
    print(f"Built {args.output} from {len(lessons)} unit(s)")


if __name__ == "__main__":
    main()
