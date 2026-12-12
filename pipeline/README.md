# Vostok-RU3 Data & Audio Pipeline (`pipeline/`)

> **Owner**: Codex Plus (`pipeline/scripts/`), consuming raw lesson extractions produced by Antigravity Pro in `data/raw/`.

## Overview

The textbook PDF (`大学俄语东方（新版）学生用书3.pdf`) is a **pure 600 DPI scanned-image PDF** (298 pages, zero embedded text). Therefore, content extraction is split into two clean stages:

1. **Page Rendering (`render_pages.py`)**: Converts PDF page ranges into readable `page_NNN.jpg` images under `data/pages/` (gitignored).
2. **Multimodal Extraction (Antigravity Pro)**: Reads rendered page images and writes structured raw unit files to `data/raw/unit_XX.json` (or companion `.md` notes).
3. **Morphology Enrichment (`enrich_morphology.py`, owned by Codex)**:
   - Reads `data/raw/unit_XX.json`
   - Uses `pymorphy3` (plus dictionary/Wiktionary lookups and textbook notes) to populate complete Russian inflection tables:
     - **Nouns**: gender, animacy, indeclinable flag, singular & plural 6 cases (with `U+0301` stress marks)
     - **Adjectives**: `m`/`f`/`n`/`pl` × 6 cases, short forms, comparative & superlative
     - **Adverbs**: comparative & superlative
     - **Verbs**: aspect, aspect pair, government patterns (`кого-что`, `кому-чему`, etc.), conjugation type, present/future 6 forms, past 4 forms, imperative, 4 participles (+ short passive past), 2 gerunds
   - Marks `morphology_verified: false` when automated inflection is ambiguous so it can be reviewed.
4. **Schema Validation (`validate_unit.py`, owned by Codex)**:
   - Validates every unit JSON against `schema/unit_vocab.schema.json`
   - Verifies combining acute accent (`U+0301`) formatting, unique stable `word_id`s, and non-empty required fields.
5. **TTS Audio Synthesis (`generate_audio.py`, owned by Codex)**:
   - Uses `edge-tts` (`ru-RU-SvetlanaNeural` for words & female dialogue lines, `ru-RU-DmitryNeural` for male dialogue lines)
   - Saves `.mp3` files under `data/audio/` and copies/links packaged audio to `android/app/src/main/assets/audio/`.
6. **SQLite Packaging (`build_sqlite.py`, owned by Codex)**:
   - Compiles validated `data/processed/unit_*.json` into the read-only SQLite database `android/app/src/main/assets/vostok_ru3.db` matching `docs/SCHEMA.md`.

## Setup

```powershell
cd C:\Users\Jinbao\.gemini\antigravity\scratch\vostok-ru3\pipeline
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

## Quick Test (`render_pages.py`)

```powershell
python pipeline/scripts/render_pages.py --start 1 --end 12 --dpi 180
```
