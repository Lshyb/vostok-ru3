"""Build cross-unit knowledge links (aspect pairs, same-root families, grammar chains, cross-unit sentences, and drill word links)."""

from __future__ import annotations

import argparse
import json
import re
from collections import defaultdict
from functools import cache
from pathlib import Path

import pymorphy3

if __package__:
    from . import validate_exam_drills as drills_mod
    from . import validate_unit as units
else:
    import validate_exam_drills as drills_mod
    import validate_unit as units

CYR_WORD_RE = re.compile(r"[а-яёА-ЯЁ\u0301]+")

# Ordered longest-first so prefixes strip cleanly to expose shared Russian roots.
RU_PREFIXES = (
    "пере", "пред", "при", "про", "под", "над", "раз", "рас", "без", "бес",
    "воз", "вос", "из", "ис", "об", "от", "до", "за", "на", "по", "вы",
    "вз", "вс", "не", "со", "у", "с", "в", "о",
)

RU_SUFFIXES = (
    "оваться", "еваться", "ировать", "ываться", "иваться",
    "овать", "евать", "аться", "яться", "иться", "ться",
    "ость", "ение", "ание", "ство", "тель", "щик", "чик",
    "нн", "енн", "овск", "еск", "ическ", "ск",
    "ый", "ий", "ой", "ая", "яя", "ое", "ее",
    "ть", "ти", "чь", "ся", "ка", "ок", "ек", "ик", "но", "о", "е",
)

# Curated thematic & grammatical chains across the 12 units of Vostok Russian 3.
GRAMMAR_CHAIN_GROUPS = [
    ("grammar_chain", "外貌与性格描写串联（U1↔U2）", ["вне́шность", "хара́ктер", "похо́жий", "вы́глядеть", "душа́"]),
    ("grammar_chain", "体与运动动词串联（U2↔U5↔U6↔U7↔U8）", ["чита́ть", "понима́ть", "расска́зывать", "вспомина́ть", "отдыха́ть", "помога́ть"]),
    ("grammar_chain", "形动词与副动词体系（U9↔U10↔U11）", ["чита́ть", "писа́ть", "изуча́ть", "открыва́ть", "создава́ть", "посеща́ть"]),
    ("topic_link", "兴趣、阅读与文化生活（U3↔U5↔U11↔U12）", ["увлече́ние", "хо́бби", "чте́ние", "библиоте́ка", "музе́й", "теа́тр", "кино́"]),
    ("topic_link", "出行与居住环境（U4↔U6）", ["путеше́ствие", "гости́ница", "общежи́тие", "биле́т", "вокза́л", "экску́рсия"]),
    ("topic_link", "节日与饮食文化（U9↔U10）", ["пра́здник", "пода́рок", "ку́хня", "блю́до", "гото́вить", "вкусный"]),
]


@cache
def _analyzer() -> pymorphy3.MorphAnalyzer:
    return pymorphy3.MorphAnalyzer(lang="ru")


def _clean(text: str) -> str:
    return text.replace(units.ACUTE, "").lower().replace("ё", "е")


@cache
def _lemmatize_token(token: str) -> set[str]:
    clean = _clean(token)
    if len(clean) < 2:
        return set()
    parses = _analyzer().parse(clean)
    forms = {clean}
    for p in parses[:3]:
        forms.add(p.normal_form.replace("ё", "е"))
    return forms


def _extract_root(lemma: str) -> str:
    stem = _clean(lemma)
    if " " in stem or "-" in stem or len(stem) < 4:
        return ""
    for pref in RU_PREFIXES:
        if stem.startswith(pref) and len(stem) - len(pref) >= 4:
            stem = stem[len(pref):]
            break
    for suf in RU_SUFFIXES:
        if stem.endswith(suf) and len(stem) - len(suf) >= 3:
            stem = stem[:-len(suf)]
            break
    # Normalize common Russian root consonant alternations at stem tail
    if len(stem) >= 4:
        return stem[:4]
    return stem if len(stem) >= 3 else ""


def build_cross_unit_links(lessons: list[dict], drill_batches: list[dict]) -> dict:
    words_by_id: dict[str, dict] = {}
    words_by_clean_lemma: dict[str, list[dict]] = defaultdict(list)
    root_buckets: dict[str, list[dict]] = defaultdict(list)

    for lesson in lessons:
        for word in lesson["words"]:
            words_by_id[word["id"]] = word
            clean_lemma = _clean(word["lemma"])
            words_by_clean_lemma[clean_lemma].append(word)
            root = _extract_root(word["lemma"])
            if root:
                root_buckets[root].append(word)

    relations: dict[tuple[str, str, str], str] = {}

    def add_rel(src: str, dst: str, rel_type: str, note: str) -> None:
        if src == dst or src not in words_by_id or dst not in words_by_id:
            return
        relations[(src, dst, rel_type)] = note

    # 1. Cross-unit (and intra-unit) aspect_pair links
    for wid, word in words_by_id.items():
        verb = (word.get("morphology") or {}).get("verb")
        if verb and verb.get("aspect_pair"):
            pair_clean = _clean(verb["aspect_pair"])
            for target in words_by_clean_lemma.get(pair_clean, []):
                if target["id"] != wid:
                    add_rel(wid, target["id"], "aspect_pair", f"体配对（第{target['unit']}课）")
                    add_rel(target["id"], wid, "aspect_pair", f"体配对（第{word['unit']}课）")

    # 2. Cross-unit same_root families (capped per word to avoid noisy fan-out)
    same_root_count: dict[str, int] = defaultdict(int)
    for root, group in root_buckets.items():
        if len(group) < 2 or len(group) > 12:
            continue
        units_present = {w["unit"] for w in group}
        if len(units_present) < 2:
            continue
        for w1 in group:
            for w2 in group:
                if w1["unit"] != w2["unit"] and same_root_count[w1["id"]] < 5:
                    add_rel(w1["id"], w2["id"], "same_root", f"同根词串联（第{w2['unit']}课）")
                    same_root_count[w1["id"]] += 1

    # 3. Curated thematic & grammatical chains across units
    for rel_type, label, lemmas in GRAMMAR_CHAIN_GROUPS:
        matched = []
        for lem in lemmas:
            matched.extend(words_by_clean_lemma.get(_clean(lem), []))
        for w1 in matched:
            for w2 in matched:
                if w1["unit"] != w2["unit"]:
                    add_rel(w1["id"], w2["id"], rel_type, label)

    # 4. Cross-unit sentence recurrences: link Unit A words to Unit B sentences containing them
    existing_word_examples: set[tuple[str, str]] = set()
    all_examples: list[tuple[int, dict]] = []
    seen_example_ids: set[str] = set()
    for lesson in lessons:
        u_num = lesson["unit_number"]
        for word in lesson["words"]:
            for ex in word["examples"]:
                existing_word_examples.add((word["id"], ex["id"]))
                if ex["id"] not in seen_example_ids:
                    seen_example_ids.add(ex["id"])
                    all_examples.append((u_num, ex))

    # Build lookup from single-word normal forms (len >= 4) -> list of words
    lemma_lookup: dict[str, list[dict]] = defaultdict(list)
    for wid, word in words_by_id.items():
        clean = _clean(word["lemma"])
        if " " not in clean and len(clean) >= 4:
            for nf in _lemmatize_token(clean):
                if len(nf) >= 4:
                    lemma_lookup[nf].append(word)

    cross_example_count: dict[str, int] = defaultdict(int)
    cross_word_examples: list[tuple[str, str]] = []
    for ex_unit, ex in all_examples:
        tokens = CYR_WORD_RE.findall(ex["ru_stressed"])
        ex_lemmas = set()
        for tok in tokens:
            ex_lemmas.update(_lemmatize_token(tok))
        matched_words: list[dict] = []
        for nf in ex_lemmas:
            matched_words.extend(lemma_lookup.get(nf, []))
        seen_w_for_ex = set()
        for w in matched_words:
            wid = w["id"]
            if wid in seen_w_for_ex or w["unit"] == ex_unit:
                continue
            seen_w_for_ex.add(wid)
            if (wid, ex["id"]) not in existing_word_examples and cross_example_count[wid] < 3:
                cross_word_examples.append((wid, ex["id"]))
                existing_word_examples.add((wid, ex["id"]))
                cross_example_count[wid] += 1

    # 5. Enrich drill_word_links by matching answer tokens against full 12-unit vocabulary
    drill_word_links: dict[str, list[str]] = {}
    for batch in drill_batches:
        for drill in batch["drills"]:
            linked = list(dict.fromkeys(wid for wid in drill.get("linked_word_ids", []) if wid in words_by_id))
            tokens = CYR_WORD_RE.findall(drill["answer_ru_stressed"])
            cand_lemmas = set()
            for tok in tokens:
                cand_lemmas.update(_lemmatize_token(tok))
            for nf in cand_lemmas:
                for w in lemma_lookup.get(nf, []):
                    if w["id"] not in linked and len(linked) < 6:
                        linked.append(w["id"])
            drill_word_links[drill["id"]] = linked

    rel_list = [
        {
            "source_word_id": src,
            "target_word_id": dst,
            "relation_type": rtype,
            "note_zh": note,
        }
        for (src, dst, rtype), note in sorted(relations.items())
    ]

    return {
        "word_relations": rel_list,
        "cross_word_examples": cross_word_examples,
        "drill_word_links": drill_word_links,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--processed-dir", type=Path, default=units.PATHS["processed_dir"])
    parser.add_argument("--raw-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--output", type=Path, default=units.PATHS["processed_dir"] / "cross_unit_links.json")
    args = parser.parse_args()

    lesson_files = sorted(args.processed_dir.glob("unit_*.json"))
    if not lesson_files:
        parser.exit(1, f"no processed unit_*.json in {args.processed_dir}\n")
    lessons = [units.read_json(p) for p in lesson_files]

    drill_files = sorted(args.raw_dir.glob("exam_unit_*.json"))
    drill_batches = [units.read_json(p) for p in drill_files]

    links = build_cross_unit_links(lessons, drill_batches)
    with units.atomic_output(args.output) as temp:
        temp.write_text(json.dumps(links, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"Linked {len(lessons)} unit(s): "
        f"{len(links['word_relations'])} word relations, "
        f"{len(links['cross_word_examples'])} cross-unit sentence links, "
        f"{len(links['drill_word_links'])} drill links -> {args.output}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
