"""Extract all official Акти́вные слова́ и выраже́ния phrases from the 12 teaching PPTXs
and replace word phrases across data/raw/unit_01..12.json.
"""

from __future__ import annotations

import argparse
import json
import re
import xml.etree.ElementTree as ET
import zipfile
from collections import Counter, defaultdict
from pathlib import Path
from tempfile import NamedTemporaryFile

import pymorphy3

if __package__:
    from . import enrich_morphology as morph
    from . import validate_unit as units
else:
    import enrich_morphology as morph
    import validate_unit as units

PPTX_ROOT = Path(r"C:\Users\Jinbao\Downloads\Compressed")
NS = {
    "a": "http://schemas.openxmlformats.org/drawingml/2006/main",
    "p": "http://schemas.openxmlformats.org/presentationml/2006/main",
}

# Verified wrapped lines where left (ZH) or right (RU) paragraphs wrapped across 2 PPTX paragraphs.
SLIDE_MERGES: dict[tuple[int, int], tuple[str, list[tuple[int, int]]]] = {
    (3, 54): ("zh", [(0, 1), (10, 11)]),
    (8, 38): ("ru", [(4, 5), (8, 9)]),
    (9, 41): ("ru", [(5, 6)]),
    (10, 34): ("zh", [(8, 9)]),
    (11, 64): ("ru", [(3, 4)]),
    (11, 65): ("ru", [(7, 8)]),
    (12, 78): ("ru", [(4, 5)]),
}

HOMOGLYPHS = str.maketrans({
    "A": "А", "B": "В", "C": "С", "E": "Е", "H": "Н", "K": "К",
    "M": "М", "O": "О", "P": "Р", "T": "Т", "X": "Х",
    "a": "а", "c": "с", "e": "е", "o": "о", "p": "р", "x": "х", "y": "у",
})

RUSSIAN_FUNCTION_STOPWORDS = frozenset({
    "в", "во", "на", "с", "со", "к", "ко", "по", "о", "об", "обо", "от", "ото",
    "до", "из", "изо", "у", "за", "для", "без", "при", "над", "под", "через",
    "между", "и", "а", "но", "или", "да", "не", "ни", "что", "чтобы", "как",
    "кто", "кой", "кого", "чего", "кому", "чему", "кем", "чем", "я", "ты", "он",
    "она", "оно", "мы", "вы", "они", "мой", "твой", "свой", "наш", "ваш",
    "это", "этот", "эта", "эти", "весь", "все", "всё", "быть", "бы", "ли",
    "же", "уже", "ещё", "очень", "сам", "себя", "тут", "там",
})


def find_pptx_files(pptx_root: Path) -> dict[int, Path]:
    files: dict[int, Path] = {}
    for path in pptx_root.rglob("*.pptx"):
        if path.name.startswith("~"):
            continue
        m = re.search(r"(?:第|урок)(\d+)", path.name, re.I)
        if m:
            unit_num = int(m.group(1))
            if 1 <= unit_num <= 12:
                files[unit_num] = path
    if len(files) != 12:
        raise RuntimeError(f"Expected 12 PPTX files under {pptx_root}, found {sorted(files)}")
    return dict(sorted(files.items()))


def apply_merges(lines: list[str], pairs: list[tuple[int, int]]) -> list[str]:
    out = list(lines)
    for a, b in sorted(pairs, reverse=True):
        sep = "" if out[a].endswith("-") else " "
        out[a] = out[a] + sep + out[b]
        del out[b]
    return out


def clean_ru(text: str) -> str:
    text = text.replace("\u2005", " ").replace("\u00a0", " ").replace("\u200b", "")
    text = re.sub(r"\s+", " ", text).strip()
    tokens = []
    for tok in text.split(" "):
        if re.search(r"[а-яА-ЯёЁ]", tok) or re.fullmatch(r"[ABCEHKMOPTXaceopxy.,!?:;]+", tok):
            tok = tok.translate(HOMOGLYPHS)
        tokens.append(tok)
    text = " ".join(tokens)
    # Fix verified typos in PPTX decks while preserving exact phrasing.
    text = text.replace("принма\u0301ть", "принима\u0301ть")
    text = text.replace("стара\u0301тьсь", "стара\u0301ться")
    text = text.replace("нахо\u0301диться", "находи\u0301ться")
    return text


def restore_missing_stress(entries: list[dict]) -> None:
    missing: set[str] = set()
    for item in entries:
        for tok in units.TOKEN.findall(item["ru_stressed"]):
            low = tok.lower()
            if units.ACUTE not in tok and "ё" not in low and sum(c in units.VOWELS for c in low) > 1:
                missing.add(low)
    positions, _ = morph.stress_tables(morph.STRESS_DIR, missing)

    def fix_tok(match: re.Match[str]) -> str:
        tok = match.group(0)
        low = tok.lower()
        if units.ACUTE not in tok and "ё" not in low and sum(c in units.VOWELS for c in low) > 1:
            pos = positions.get(low)
            if pos and 0 < pos <= len(tok) and tok[pos - 1].lower() in units.VOWELS:
                return tok[:pos] + units.ACUTE + tok[pos:]
        return tok

    for item in entries:
        item["ru_stressed"] = units.TOKEN.sub(fix_tok, item["ru_stressed"])
        err = units.stress_error(item["ru_stressed"], require=True)
        if err:
            raise ValueError(f"{item['id']} ({item['ru_stressed']!r}): {err}")


def extract_all_active_phrases(pptx_root: Path) -> list[dict]:
    files = find_pptx_files(pptx_root)
    all_entries: list[dict] = []

    for unit_num, pptx_path in files.items():
        with zipfile.ZipFile(pptx_path) as z:
            slides = sorted(
                [n for n in z.namelist() if re.match(r"ppt/slides/slide\d+\.xml$", n)],
                key=lambda s: int(re.search(r"(\d+)", s).group(1)),
            )
            tekst_slide: int | None = None
            unit_items: list[dict] = []

            for s in slides:
                sn = int(re.search(r"(\d+)", s).group(1))
                root_el = ET.fromstring(z.read(s))
                all_txt = " ".join("".join(p.itertext()).strip() for p in root_el.findall(".//a:p", NS))
                if re.search(r"\bТЕКСТ\b", all_txt) and tekst_slide is None:
                    tekst_slide = sn
                if "Акти" in all_txt and "выраже" in all_txt:
                    shapes: list[list[str]] = []
                    for sp in root_el.findall(".//p:sp", NS):
                        ps = ["".join(p.itertext()).strip() for p in sp.findall(".//a:p", NS)]
                        ps = [x for x in ps if x]
                        if len(ps) >= 3 and "大学俄语" not in ps[0] and "Акти" not in ps[0]:
                            shapes.append(ps)
                    if len(shapes) != 2:
                        raise RuntimeError(f"U{unit_num:02d} slide {sn}: expected 2 boxes, got {len(shapes)}")
                    zh_lines, ru_lines = shapes[0], shapes[1]
                    if (unit_num, sn) in SLIDE_MERGES:
                        side, pairs = SLIDE_MERGES[(unit_num, sn)]
                        if side == "zh":
                            zh_lines = apply_merges(zh_lines, pairs)
                        else:
                            ru_lines = apply_merges(ru_lines, pairs)
                    if len(zh_lines) != len(ru_lines):
                        raise RuntimeError(
                            f"U{unit_num:02d} slide {sn}: alignment mismatch {len(zh_lines)} vs {len(ru_lines)}"
                        )
                    src = "dialogue" if (tekst_slide is None or sn < tekst_slide) else "text"
                    for zh, ru in zip(zh_lines, ru_lines):
                        idx = len(unit_items) + 1
                        pid = f"u{unit_num:02d}_ap_{idx:03d}"
                        unit_items.append({
                            "id": pid,
                            "unit": unit_num,
                            "slide_num": sn,
                            "ru_stressed": clean_ru(ru),
                            "zh": re.sub(r"\s+", " ", zh).strip(),
                            "source": src,
                            "audio_path": f"audio/phrases/{pid}.mp3",
                        })
            all_entries.extend(unit_items)

    restore_missing_stress(all_entries)
    return all_entries


def clean_lemma(s: str) -> str:
    return s.replace(units.ACUTE, "").lower().replace("ё", "е")


def replace_unit_phrases(entries: list[dict], raw_dir: Path) -> dict[int, tuple[int, int]]:
    analyzer = pymorphy3.MorphAnalyzer(lang="ru")
    by_unit: dict[int, list[dict]] = defaultdict(list)
    for item in entries:
        by_unit[item["unit"]].append(item)

    stats: dict[int, tuple[int, int]] = {}
    for unit_num in range(1, 13):
        unit_path = raw_dir / f"unit_{unit_num:02d}.json"
        unit_data = units.read_json(unit_path)
        words = unit_data["words"]

        # Clear old phrases from every word without altering word IDs.
        for w in words:
            w["phrases"] = []

        # Build lookup structures for unit words.
        lemma_to_words: dict[str, list[dict]] = defaultdict(list)
        all_lemma_norms: dict[str, set[str]] = {}
        for w in words:
            cl = clean_lemma(w["lemma"])
            for part in re.split(r"[\s/-]+", cl):
                if len(part) >= 2:
                    lemma_to_words[part].append(w)
            norms = {cl}
            for tok in re.findall(r"[а-яё]+", cl):
                norms.add(tok)
                for p in analyzer.parse(tok)[:2]:
                    norms.add(p.normal_form.replace("ё", "е"))
            all_lemma_norms[w["id"]] = norms

        assigned_counts: Counter[str] = Counter()
        phrase_to_word: dict[str, str] = {}

        for item in by_unit[unit_num]:
            ru_plain = clean_lemma(item["ru_stressed"])
            tokens = re.findall(r"[а-я]+", ru_plain)
            candidate_scores: Counter[str] = Counter()

            for tok in tokens:
                is_stop = tok in RUSSIAN_FUNCTION_STOPWORDS
                tok_norms = {tok}
                for p in analyzer.parse(tok)[:3]:
                    tok_norms.add(p.normal_form.replace("ё", "е"))
                weight = 1 if is_stop else 4
                for w in words:
                    w_cl = clean_lemma(w["lemma"])
                    if tok == w_cl or w_cl in ru_plain and len(w_cl) >= 4:
                        candidate_scores[w["id"]] += 10
                    overlap = tok_norms & all_lemma_norms[w["id"]]
                    if overlap:
                        candidate_scores[w["id"]] += weight + (2 if w_cl in overlap else 0)

            if candidate_scores:
                # Pick highest match score; break ties toward words with fewer phrases so distribution stays even.
                best_wid = max(
                    candidate_scores.keys(),
                    key=lambda wid: (candidate_scores[wid], -assigned_counts[wid]),
                )
            else:
                # Fallback: pick least-assigned noun/verb/phrase in this unit.
                fallback_pool = [w for w in words if w["pos"] in ("phrase", "verb", "noun", "adj")] or words
                best_wid = min(fallback_pool, key=lambda w: assigned_counts[w["id"]])["id"]

            assigned_counts[best_wid] += 1
            phrase_to_word[item["id"]] = best_wid
            target_word = next(w for w in words if w["id"] == best_wid)
            target_word["phrases"].append({
                "id": item["id"],
                "ru_stressed": item["ru_stressed"],
                "zh": item["zh"],
                "audio_path": item["audio_path"],
                "source": item["source"],
            })

        # Persist word_id mapping on entries for downstream exam_drills linking.
        for item in by_unit[unit_num]:
            item["word_id"] = phrase_to_word[item["id"]]

        write_json_atomic(unit_path, unit_data)
        stats[unit_num] = (len(by_unit[unit_num]), len([w for w in words if w["phrases"]]))

    return stats


def write_json_atomic(path: Path, data: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False, suffix=path.suffix) as f:
        temp = Path(f.name)
    try:
        temp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pptx-root", type=Path, default=PPTX_ROOT)
    parser.add_argument("--raw-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument(
        "--out-json",
        type=Path,
        default=units.PATHS["raw_dir"] / "active_phrases_all.json",
    )
    args = parser.parse_args()

    entries = extract_all_active_phrases(args.pptx_root)
    stats = replace_unit_phrases(entries, args.raw_dir)
    payload = {"total": len(entries), "phrases": entries}
    write_json_atomic(args.out_json, payload)

    print(f"OK: extracted {len(entries)} official active phrases -> {args.out_json}")
    for u, (p_cnt, w_cnt) in sorted(stats.items()):
        print(f"  U{u:02d}: {p_cnt} phrases attached across {w_cnt} words")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
