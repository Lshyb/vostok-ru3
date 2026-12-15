"""Refine all 12 data/raw/exam_unit_01..12.json files according to the user's 3 textbook rules:
1. 三、造句 (sentence_making): ONLY the textbook 课后黄绿框 (yellow-green box) vocabulary drills.
2. 五、汉译俄 (zh_to_ru): ONLY full-sentence textbook exercises marked "将句子(笔)译成俄语".
3. 四、连词成句 (sentence_builder): ONLY authentic comma-word textbook 连词成句 + balanced moderate-length (6–13 word) dialogue/text sentences.
"""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from tempfile import NamedTemporaryFile

import pymorphy3

if __package__:
    from . import validate_exam_drills as drills_mod
    from . import validate_unit as units
else:
    import validate_exam_drills as drills_mod
    import validate_unit as units

ANALYZER = pymorphy3.MorphAnalyzer(lang="ru")

UNIT_GRAMMAR_HINTS = {
    1: "俄罗斯人姓名变格 / когда́ 时间从句与动词体对比",
    2: "带前缀运动动词搭配与语义辨析",
    3: "带 -ся 动词意义及 ни-/не- 否定代词副词",
    4: "不定代词/不定副词与直接引语转间接引语",
    5: "动词过去时体（未完成体过程/反复 vs 完成体一次性结果）",
    6: "动词将来时体、бы 假定式与 если 条件从句",
    7: "动词命令式体的用法与说明从句",
    8: "动词不定式体的用法与形容词短尾接格",
    9: "主动形动词构成与用法、集合数词",
    10: "被动形动词及短尾形式用法",
    11: "未完成体/完成体副动词构成与句法作用",
    12: "反身代词 себя́、限定代词 сам 与 чей/что 定语从句",
}

# Verified yellow-green box drill ID prefixes per unit (Image 1 format).
YG_BOX_PREFIXES: dict[int, tuple[str, ...]] = {
    1: ("u01_dd_sledit_", "u01_dd_ravnyatsya_"),
    2: ("u02_dd_otnositsya_", "u02_dd_predstavlyat_"),
    3: ("u03_dd_lex_03", "u03_dd_lex_04", "u03_dd_lex_05", "u03_dd_lex_06", "u03_dd_lex_07"),
    4: ("u04_dd_posetit", "u04_dd_osmotret", "u04_dd_napomnit_", "u04_dd_izvestnyi"),
    5: ("u05_dd_privodit_", "u05_dd_sposobstvovat_"),
    6: ("u06_dd_sdavat_", "u06_dd_snimat_", "u06_dd_podavat_", "u06_dd_prikhoditsya_"),
    7: ("u07_dd_kazatsya_", "u07_dd_okazyvatsya_"),
    8: ("u08_dd_vypisyvat_", "u08_dd_soedinyat_"),
    9: ("u09_dd_otmechat_", "u09_dd_prinimat_"),
    10: ("u10_dd_razdelit_", "u10_dd_obespechit_"),
    11: ("u11_dd_oglyadyvatsya_", "u11_dd_dostavlyat_"),
    12: ("u12_dd_nablyudat_", "u12_dd_nastraivat_"),
}

# Non-full-sentence zh_to_ru IDs to drop (bracket completion, phrase-only, dialogue blanks).
EXCLUDED_ZH_TO_RU_PREFIXES: dict[int, tuple[str, ...]] = {
    1: ("u01_tr_gram_",),
    2: ("u02_tr_gr6_",),
    5: ("u05_tr_gr15_",),
    6: ("u06_tr_lex3_", "u06_tr_gr03_"),
}

TEXTBOOK_SB_PREFIXES: dict[int, tuple[str, ...]] = {
    1: ("u01_sb_0",),
    3: ("u03_sb_gr_",),
    8: ("u08_sb_gr16_",),
    9: ("u09_sb_gr08_", "u09_sb_gr14_"),
    10: ("u10_sb_gr08_",),
    12: ("u12_sb_gr02_", "u12_sb_gr10_"),
}


def write_json_atomic(path: Path, data: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False, suffix=path.suffix) as f:
        temp = Path(f.name)
    try:
        temp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)


def to_base_word_prompt(ru_stressed: str) -> str:
    """Convert an inflected stressed Russian sentence into a textbook-style comma-separated base-form prompt."""
    clean_sent = re.sub(r"^[—–-]\s*", "", ru_stressed.strip())
    tokens = re.findall(r"[а-яёА-ЯЁ\u0301-]+", clean_sent)
    lemmas: list[str] = []
    for tok in tokens:
        plain = tok.replace(units.ACUTE, "").lower()
        parses = ANALYZER.parse(plain)
        if parses:
            p = parses[0]
            pos = p.tag.POS
            if pos in ("PREP", "CONJ", "PRCL", "INTJ", "PRED"):
                lemmas.append(tok.lower() if lemmas else tok)
                continue
            if pos in ("NOUN", "ADJF", "ADJS", "VERB", "INFN", "PRTF", "PRTS"):
                nf = p.normal_form
                if "Name" in p.tag or "Surn" in p.tag or "Geox" in p.tag:
                    nf = nf.capitalize()
                lemmas.append(nf)
                continue
        lemmas.append(plain)
    return ", ".join(lemmas) + "."


def clean_matched_sentence_pair(ru_part: str, zh_part: str) -> tuple[str, str]:
    ru = re.sub(r"^[—–-]\s*", "", ru_part).strip()
    # Avoid unbalanced stray opening/closing guillemets when extracting one sentence from a quote block.
    if ru.count("«") != ru.count("»"):
        ru = ru.lstrip("«").rstrip("»")
    zh = re.sub(r"^[—–-]+\s*", "", zh_part).strip()
    if zh.count("“") != zh.count("”"):
        zh = zh.lstrip("“").rstrip("”")
    return ru.strip(), zh.strip()


def extract_moderate_sentences(unit_proc: dict, target_count: int) -> list[dict]:
    """Select balanced moderate-length (6–13 words) dialogue + main-text sentences for 连词成句."""
    examples_by_id: dict[str, dict] = {}
    for w in unit_proc["words"]:
        for ex in w.get("examples", []):
            if ex.get("source") in ("text", "dialogue") and ex["id"] not in examples_by_id:
                examples_by_id[ex["id"]] = ex

    text_pool: list[tuple[dict, str, str, int]] = []
    dlg_pool: list[tuple[dict, str, str, int]] = []

    for ex in examples_by_id.values():
        ru_raw = re.sub(r"^[—–-]\s*", "", ex["ru_stressed"].strip())
        zh_raw = re.sub(r"^[—–-]+\s*", "", ex["zh"].strip())
        ru_parts = [s.strip() for s in re.split(r"(?<=[.!?])\s+", ru_raw) if s.strip()]
        zh_parts = [s.strip() for s in re.split(r"(?<=[。！？])\s*", zh_raw) if s.strip()]
        if len(ru_parts) != len(zh_parts):
            continue
        # Prefer examples whose first or second aligned sentence has clean 6–13 words.
        best: tuple[str, str, int] | None = None
        for r_p, z_p in zip(ru_parts, zh_parts):
            sru, szh = clean_matched_sentence_pair(r_p, z_p)
            wc = len(re.findall(r"[а-яёА-ЯЁ\u03010-9-]+", sru))
            if 6 <= wc <= 13 and len(szh) >= 4 and not re.search(r"[0-9]{4}", sru):
                if best is None or abs(wc - 9) < abs(best[2] - 9):
                    best = (sru, szh, wc)
        if best is None:
            continue
        sru, szh, wc = best
        err = units.stress_error(sru, require=True)
        if err:
            continue
        entry = (ex, sru, szh, wc)
        if ex["source"] == "text":
            text_pool.append(entry)
        else:
            dlg_pool.append(entry)

    # Sort closest to 9 words (ideal medium exam length)
    text_pool.sort(key=lambda t: abs(t[3] - 9))
    dlg_pool.sort(key=lambda t: abs(t[3] - 9))

    # Interleave 50/50 text + dialogue up to target_count
    chosen: list[tuple[dict, str, str, int]] = []
    ti = di = 0
    while len(chosen) < target_count and (ti < len(text_pool) or di < len(dlg_pool)):
        if ti < len(text_pool):
            chosen.append(text_pool[ti])
            ti += 1
        if len(chosen) < target_count and di < len(dlg_pool):
            chosen.append(dlg_pool[di])
            di += 1

    if len(chosen) < target_count:
        raise RuntimeError(
            f"Unit {unit_proc['unit_number']}: only {len(chosen)} moderate sentences found (needed {target_count})"
        )

    out: list[dict] = []
    u = unit_proc["unit_number"]
    for idx, (ex, sru, szh, _wc) in enumerate(chosen, 1):
        src_zh = "主课文" if ex["source"] == "text" else "对话"
        out.append({
            "id": f"u{u:02d}_sb_txt_{idx:02d}",
            "unit": u,
            "drill_type": "sentence_builder",
            "section": "text",
            "page_num": ex.get("page_num"),
            "title": f"正文连词成句 {idx}（{src_zh}）",
            "prompt_text": to_base_word_prompt(sru),
            "answer_ru_stressed": sru,
            "answer_zh": szh,
            "grammar_note": f"出自第 {u} 课{src_zh} · 重点考点：{UNIT_GRAMMAR_HINTS[u]}。请根据括号/原型词还原变格变位与语序。",
            "linked_word_ids": [],
            "audio_path": ex.get("audio_path"),
        })
    return out


def rewrite_yg_prompt(drill: dict) -> str:
    p = drill["prompt_text"]
    p = p.replace("请听读并翻译", "请结合该词义项与搭配造句，并对照课本黄绿框示范句")
    p = p.replace("请阅读并翻译例句，掌握核心搭配。", "请结合课本黄绿框该义项的接格搭配造句，并对照示范句。")
    p = re.sub(r"请说明\s*([^的]+)\s*的意义与搭配（([^）]+)），并翻译例句：", r"请用 \1（\2）该义项与搭配造句（对照黄绿框示范句）：", p)
    return p


def refine_all(raw_dir: Path, processed_dir: Path) -> None:
    totals: dict[str, int] = {}

    for u in range(1, 13):
        exam_path = raw_dir / f"exam_unit_{u:02d}.json"
        exam_data = units.read_json(exam_path)
        old_drills = exam_data["drills"]
        unit_proc = units.read_json(processed_dir / f"unit_{u:02d}.json")

        refined: list[dict] = []

        # 1. 一、短语翻译 (keep as-is)
        refined.extend(d for d in old_drills if d["drill_type"] == "phrase_translation")

        # 2. 二、填空 (keep as-is)
        refined.extend(d for d in old_drills if d["drill_type"] == "fill_blank")

        # 3. 三、造句 (STRICTLY yellow-green box drills only!)
        yg_prefixes = YG_BOX_PREFIXES[u]
        for d in old_drills:
            if d["drill_type"] == "sentence_making" and d["id"].startswith(yg_prefixes):
                updated = dict(d)
                updated["section"] = "lexics"
                updated["prompt_text"] = rewrite_yg_prompt(updated)
                refined.append(updated)

        # 4. 四、连词成句 (ONLY textbook comma-word 连词成句 + 6 or 8 moderate 6–13 word dialogue/text sentences)
        sb_prefixes = TEXTBOOK_SB_PREFIXES.get(u, ())
        kept_tb_sb = [
            dict(d) for d in old_drills
            if d["drill_type"] == "sentence_builder" and sb_prefixes and d["id"].startswith(sb_prefixes)
        ]
        refined.extend(kept_tb_sb)
        target_mod = 6 if kept_tb_sb else 8
        refined.extend(extract_moderate_sentences(unit_proc, target_mod))

        # 5a. 五、俄译汉 (keep as-is)
        refined.extend(d for d in old_drills if d["drill_type"] == "ru_to_zh")

        # 5b. 五、汉译俄 (STRICTLY full-sentence zh->ru translation only)
        tr_excl = EXCLUDED_ZH_TO_RU_PREFIXES.get(u, ())
        for d in old_drills:
            if d["drill_type"] == "zh_to_ru":
                if tr_excl and d["id"].startswith(tr_excl):
                    continue
                refined.append(dict(d))

        write_json_atomic(exam_path, {"unit_number": u, "drills": refined})

        uc: dict[str, int] = {}
        for d in refined:
            uc[d["drill_type"]] = uc.get(d["drill_type"], 0) + 1
            totals[d["drill_type"]] = totals.get(d["drill_type"], 0) + 1
        print(
            f"U{u:02d} ({len(refined):3d}): "
            f"pt={uc.get('phrase_translation',0):2d} | "
            f"fb={uc.get('fill_blank',0):2d} | "
            f"sm={uc.get('sentence_making',0):2d} | "
            f"sb={uc.get('sentence_builder',0):2d} (tb={len(kept_tb_sb):2d}+txt={target_mod}) | "
            f"rz={uc.get('ru_to_zh',0):2d} | "
            f"tr={uc.get('zh_to_ru',0):2d}"
        )

    print(f"REFINED TOTAL: {sum(totals.values())} -> {totals}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--raw-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--processed-dir", type=Path, default=units.PATHS["processed_dir"])
    args = parser.parse_args()
    refine_all(args.raw_dir, args.processed_dir)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
