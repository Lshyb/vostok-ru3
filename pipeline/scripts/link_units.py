"""Build cross-unit knowledge links (aspect pairs, same-root families, grammar chains, cross-unit sentences, and drill word links)."""

from __future__ import annotations

import argparse
from difflib import SequenceMatcher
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

# Curated Russian antonym pairs across Vostok Russian 3.
ANTONYM_PAIRS = [
    ("высо́кий", "ни́зкий"), ("худо́й", "по́лный"), ("весёлый", "гру́стный"),
    ("ве́село", "гру́стно"), ("до́брый", "злой"), ("лёгкий", "тру́дный"),
    ("лёгкий", "тяжёлый"), ("легко́", "тру́дно"), ("акти́вный", "пасси́вный"),
    ("акти́вно", "пасси́вно"), ("положи́тельный", "отрица́тельный"),
    ("вне́шний", "вну́тренний"), ("нача́ло", "коне́ц"), ("начина́ть", "зака́нчивать"),
    ("нача́ть", "зако́нчить"), ("успе́х", "неуда́ча"), ("просто́й", "сло́жный"),
    ("совреме́нный", "дре́вний"), ("совреме́нный", "стари́нный"),
    ("свобо́дный", "за́нятый"), ("бе́дный", "бога́тый"), ("молодо́й", "ста́рый"),
    ("но́вый", "ста́рый"), ("ча́сто", "ре́дко"), ("ча́стый", "ре́дкий"),
    ("бы́стро", "ме́дленно"), ("бы́стрый", "ме́дленный"),
    ("ра́но", "по́здно"), ("светлый", "тёмный"), ("гро́мкий", "ти́хий"),
    ("гро́мко", "ти́хо"), ("по́льза", "вред"), ("поле́зный", "вре́дный"),
    ("побе́да", "пораже́ние"), ("вы́играть", "проигра́ть"),
    ("соглаша́ться", "отка́зываться"), ("согласи́ться", "отказа́ться"),
    ("покупа́ть", "продава́ть"), ("купи́ть", "прода́ть"),
    ("забыва́ть", "по́мнить"), ("забы́ть", "вспо́мнить"),
    ("увели́чивать", "уменьша́ть"), ("увели́чить", "уменьши́ть"),
    ("повыша́ть", "понижа́ть"), ("повы́сить", "пони́зить"),
    ("вверх", "вниз"), ("вперёд", "наза́д"), ("вле́во", "впра́во"),
    ("оптими́ст", "пессими́ст"), ("экстраве́рт", "интрове́рт"),
    ("пла́тный", "беспла́тный"), ("пла́тно", "беспла́тно"),
    ("открыва́ть", "закрыва́ть"), ("откры́ть", "закры́ть"),
    ("включа́ть", "выключа́ть"), ("включи́ть", "вы́ключить"),
    ("приезжа́ть", "уезжа́ть"), ("прие́хать", "уе́хать"),
    ("приходи́ть", "уходи́ть"), ("прийти́", "уйти́"),
    ("входи́ть", "выходи́ть"), ("войти́", "вы́йти"),
    ("одева́ться", "раздева́ться"), ("оде́ться", "разде́ться"),
    ("надева́ть", "снима́ть"), ("наде́ть", "снять"),
    ("люби́ть", "ненави́деть"), ("друг", "враг"), ("правда", "ложь"),
    ("хорошо́", "пло́хо"), ("хоро́ший", "плохо́й"), ("тепло́", "хо́лодно"),
    ("тёплый", "холо́дный"), ("интере́сный", "ску́чный"), ("ве́жливо", "гру́бо"),
    ("ве́жливый", "гру́бый"), ("бо́льший", "ме́ньший"), ("лу́чший", "ху́дший"),
    ("прибавля́ть", "отнима́ть"), ("приба́вить", "отня́ть"),
    ("жизнь", "смерть"), ("живо́й", "мёртвый"), ("мир", "война́"),
]

# Curated Russian synonym and near-synonym clusters across Vostok Russian 3.
SYNONYM_CLUSTERS = [
    ("synonym", ["хо́бби", "увлече́ние"]),
    ("synonym", ["гости́ница", "оте́ль"]),
    ("synonym", ["вне́шность", "вид", "о́блик"]),
    ("synonym", ["происходи́ть", "случа́ться"]),
    ("synonym", ["произойти́", "случи́ться"]),
    ("synonym", ["гла́вный", "основно́й"]),
    ("synonym", ["кра́ткий", "коро́ткий"]),
    ("synonym", ["ве́жливый", "воспи́танный"]),
    ("synonym", ["сообща́ть", "информи́ровать"]),
    ("synonym", ["переводи́ть", "толкова́ть"]),
    ("synonym", ["зака́нчивать", "заверша́ть"]),
    ("synonym", ["зако́нчить", "заверши́ть"]),
    ("synonym", ["свобо́дный", "неза́нятый"]),
    ("near_synonym", ["прекра́сный", "чуде́сный", "замеча́тельный", "великоле́пный", "чу́дный"]),
    ("near_synonym", ["путеше́ствие", "пое́здка", "экску́рсия", "тур"]),
    ("near_synonym", ["огро́мный", "большо́й", "кру́пный"]),
    ("near_synonym", ["ра́достный", "весёлый", "счастли́вый"]),
    ("near_synonym", ["печа́льный", "гру́стный"]),
    ("near_synonym", ["тру́дный", "сло́жный", "тяжёлый"]),
    ("near_synonym", ["лёгкий", "просто́й"]),
    ("near_synonym", ["ну́жный", "необходи́мый", "ва́жный"]),
    ("near_synonym", ["знамени́тый", "изве́стный", "популя́рный"]),
    ("near_synonym", ["краси́вый", "симпати́чный", "привлека́тельный"]),
    ("near_synonym", ["разгова́ривать", "бесе́довать", "обща́ться"]),
    ("near_synonym", ["помога́ть", "подде́рживать"]),
    ("near_synonym", ["помо́чь", "поддержа́ть"]),
    ("near_synonym", ["по́мнить", "вспомина́ть", "запомина́ть"]),
    ("near_synonym", ["носи́ть", "одева́ться", "надева́ть"]),
    ("near_synonym", ["смотре́ть", "гляде́ть", "вы́глядеть"]),
    ("near_synonym", ["учи́ться", "занима́ться", "изуча́ть"]),
    ("near_synonym", ["хара́ктер", "темпера́мент", "нрав"]),
    ("near_synonym", ["профе́ссия", "специа́льность"]),
    ("near_synonym", ["вку́сный", "аппети́тный"]),
]

ZH_GLOSS_STOPWORDS = {
    "进行", "表示", "东西", "人们", "情况", "方式", "关系", "一种", "某人", "某事",
    "可以", "成为", "用于", "问题", "方面", "工作", "生活", "时间", "地方", "意思",
    "主要", "非常", "其他", "各种", "自己", "有关", "属于", "发生", "出现", "部分",
    "标准", "状态", "过程", "特征", "意义", "内容", "目的", "结果",
}


@cache
def _analyzer() -> pymorphy3.MorphAnalyzer:
    return pymorphy3.MorphAnalyzer(lang="ru")


def _clean(text: str) -> str:
    return text.replace(units.ACUTE, "").lower().replace("ё", "е")


def _levenshtein(a: str, b: str) -> int:
    if a == b:
        return 0
    if abs(len(a) - len(b)) > 2:
        return 3
    if len(a) < len(b):
        a, b = b, a
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        curr = [i]
        for j, cb in enumerate(b, 1):
            cost = 0 if ca == cb else 1
            curr.append(min(curr[-1] + 1, prev[j] + 1, prev[j - 1] + cost))
        prev = curr
    return prev[-1]


def _zh_clauses(meaning_zh: str) -> list[str]:
    no_paren = re.sub(r"[（(][^）)]*[）)]", "", meaning_zh)
    parts = [p.strip(" 。；;，,、·…") for p in re.split(r"[；;，,、/]+", no_paren)]
    return [p for p in parts if len(p) >= 2 and p not in ZH_GLOSS_STOPWORDS]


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

    # 3b. Antonyms (curated pairs + ne-/bez- morphological negation pairs)
    antonym_count: dict[str, int] = defaultdict(int)

    def link_pair(w1: dict, w2: dict, rel_type: str, note: str, counter: dict[str, int], cap: int = 3) -> None:
        if w1["id"] == w2["id"]:
            return
        if counter[w1["id"]] < cap:
            add_rel(w1["id"], w2["id"], rel_type, note)
            counter[w1["id"]] += 1
        if counter[w2["id"]] < cap:
            add_rel(w2["id"], w1["id"], rel_type, note)
            counter[w2["id"]] += 1

    for a_lem, b_lem in ANTONYM_PAIRS:
        for w1 in words_by_clean_lemma.get(_clean(a_lem), []):
            for w2 in words_by_clean_lemma.get(_clean(b_lem), []):
                link_pair(w1, w2, "antonym", f"反义词（第{w2['unit']}课）" if w1["unit"] != w2["unit"] else "反义词", antonym_count)

    for clean_lem, group in words_by_clean_lemma.items():
        if clean_lem.startswith("не") and len(clean_lem) >= 6:
            base = clean_lem[2:]
            for w_neg in group:
                for w_pos in words_by_clean_lemma.get(base, []):
                    if w_neg["pos"] == w_pos["pos"]:
                        add_rel(w_neg["id"], w_pos["id"], "antonym", "否定反义词")
                        add_rel(w_pos["id"], w_neg["id"], "antonym", "否定反义词")
        for bez in ("без", "бес"):
            if clean_lem.startswith(bez) and len(clean_lem) >= 7:
                base = clean_lem[3:]
                for w_neg in group:
                    for w_pos in words_by_clean_lemma.get(base, []):
                        if w_neg["pos"] == w_pos["pos"]:
                            add_rel(w_neg["id"], w_pos["id"], "antonym", "否定反义词")
                            add_rel(w_pos["id"], w_neg["id"], "antonym", "否定反义词")

    # 3c. Synonyms & Near-Synonyms (curated clusters + textbook comparison drills + same-POS gloss match)
    syn_count: dict[str, int] = defaultdict(int)
    near_count: dict[str, int] = defaultdict(int)

    for rel_type, cluster in SYNONYM_CLUSTERS:
        matched = []
        for lem in cluster:
            matched.extend(words_by_clean_lemma.get(_clean(lem), []))
        cnt = syn_count if rel_type == "synonym" else near_count
        lbl = "同义词" if rel_type == "synonym" else "近义词"
        for i, w1 in enumerate(matched):
            for w2 in matched[i + 1 :]:
                link_pair(w1, w2, rel_type, lbl, cnt, cap=4)

    # Extract textbook-curated comparison sets from word_deep_dive drills (e.g. "носи́ть / ходи́ть / одева́ться")
    for batch in drill_batches:
        for dr in batch.get("drills", []):
            if dr.get("drill_type") == "word_deep_dive" and "/" in dr.get("title", ""):
                tokens = [t.strip() for t in dr["title"].split(":", 1)[-1].split("：", 1)[-1].split("/")]
                matched = []
                for tok in tokens:
                    cyr = CYR_WORD_RE.findall(tok)
                    if cyr:
                        matched.extend(words_by_clean_lemma.get(_clean(cyr[0]), []))
                for i, w1 in enumerate(matched):
                    for w2 in matched[i + 1 :]:
                        if w1["pos"] == w2["pos"]:
                            link_pair(w1, w2, "near_synonym", "教材近义辨析", near_count, cap=4)

    # Same-POS Chinese gloss clusters (restricted to small specific clusters 2..4 to prevent noise)
    full_gloss_buckets: dict[tuple[str, str], list[dict]] = defaultdict(list)
    sub_gloss_buckets: dict[tuple[str, str], list[dict]] = defaultdict(list)
    for wid, w in words_by_id.items():
        if w["pos"] == "phrase":
            continue
        clauses = _zh_clauses(w["meaning_zh"])
        if len(clauses) == 1:
            full_gloss_buckets[(w["pos"], clauses[0])].append(w)
        for cl in clauses:
            sub_gloss_buckets[(w["pos"], cl)].append(w)

    for (pos, _), group in full_gloss_buckets.items():
        if 2 <= len(group) <= 4:
            for i, w1 in enumerate(group):
                for w2 in group[i + 1 :]:
                    if (
                        _clean(w1["lemma"]) != _clean(w2["lemma"])
                        and (w1["id"], w2["id"], "aspect_pair") not in relations
                    ):
                        link_pair(w1, w2, "synonym", "同义词", syn_count, cap=3)

    for (pos, _), group in sub_gloss_buckets.items():
        if 2 <= len(group) <= 4:
            for i, w1 in enumerate(group):
                for w2 in group[i + 1 :]:
                    if (
                        _clean(w1["lemma"]) != _clean(w2["lemma"])
                        and (w1["id"], w2["id"], "synonym") not in relations
                        and (w1["id"], w2["id"], "aspect_pair") not in relations
                    ):
                        link_pair(w1, w2, "near_synonym", "近义词", near_count, cap=3)

    # 3d. Lookalikes (confusable orthography with distinct root & no existing semantic/aspect link)
    existing_pairs = {(s, d) for (s, d, _) in relations}
    look_count: dict[str, int] = defaultdict(int)
    single_words = [
        (w, _clean(w["lemma"]), _extract_root(w["lemma"]))
        for w in words_by_id.values()
        if " " not in _clean(w["lemma"]) and len(_clean(w["lemma"])) >= 5
    ]
    by_prefix2: dict[str, list[tuple[dict, str, str]]] = defaultdict(list)
    by_suffix3: dict[str, list[tuple[dict, str, str]]] = defaultdict(list)
    for item in single_words:
        by_prefix2[item[1][:2]].append(item)
        by_suffix3[item[1][-3:]].append(item)

    look_candidates: dict[str, list[tuple[float, dict]]] = defaultdict(list)
    seen_checked: set[tuple[str, str]] = set()
    for bucket in list(by_prefix2.values()) + list(by_suffix3.values()):
        if len(bucket) < 2:
            continue
        for i, (w1, c1, r1) in enumerate(bucket):
            for w2, c2, r2 in bucket[i + 1 :]:
                if w1["id"] == w2["id"] or c1 == c2:
                    continue
                pair_key = (min(w1["id"], w2["id"]), max(w1["id"], w2["id"]))
                if pair_key in seen_checked:
                    continue
                seen_checked.add(pair_key)
                if (w1["id"], w2["id"]) in existing_pairs or (w2["id"], w1["id"]) in existing_pairs:
                    continue
                if r1 and r2 and r1 == r2:
                    continue
                if {w1["pos"], w2["pos"]} == {"adj", "adv"} and c1[: min(len(c1), len(c2)) - 2] == c2[: min(len(c1), len(c2)) - 2]:
                    continue
                dist = _levenshtein(c1, c2)
                max_dist = 1 if min(len(c1), len(c2)) <= 5 else 2
                if dist <= max_dist:
                    ratio = SequenceMatcher(None, c1, c2).ratio()
                    if ratio >= 0.76:
                        look_candidates[w1["id"]].append((ratio, w2))
                        look_candidates[w2["id"]].append((ratio, w1))

    for wid, cand_list in look_candidates.items():
        cand_list.sort(key=lambda x: (-x[0], x[1]["unit"], x[1]["id"]))
        for _, target in cand_list[:2]:
            if look_count[wid] < 2:
                add_rel(wid, target["id"], "lookalike", "形近词")
                look_count[wid] += 1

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
