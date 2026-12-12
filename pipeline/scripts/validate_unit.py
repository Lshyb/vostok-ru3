"""Validate one or more units, including shared examples and Russian stress."""

from __future__ import annotations

import argparse
import json
import re
import unicodedata
from contextlib import contextmanager
from pathlib import Path
from tempfile import NamedTemporaryFile

from jsonschema import Draft202012Validator

ROOT = Path(__file__).resolve().parents[2]


def read_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


CONFIG = read_json(ROOT / "pipeline/config.json")
PATHS = {name: ROOT / path for name, path in CONFIG["paths"].items()}
SCHEMA = read_json(ROOT / "schema/unit_vocab.schema.json")
VALIDATOR = Draft202012Validator(SCHEMA)
WORD_VALIDATOR = VALIDATOR.evolve(schema=SCHEMA["$defs"]["word"])
ACUTE = "\u0301"
VOWELS = "аеиоуыэюя"
TOKEN = re.compile(r"[а-яёА-ЯЁ\u0301]+")
METADATA = {"gender", "animacy", "aspect", "government", "conjugation_type"}


def forms(node, path=()):
    """Yield editable leaves of the Russian form tables, excluding grammar notes."""
    if isinstance(node, dict):
        for key, value in node.items():
            if key in METADATA:
                continue
            if isinstance(value, str):
                yield path + (key,), node
            elif isinstance(value, dict):
                yield from forms(value, path + (key,))


def stress_error(text: str, require: bool = True) -> str | None:
    if not text.strip():
        return "empty text"
    for i, char in enumerate(text):
        if char == ACUTE:
            if not i or text[i - 1].lower() not in VOWELS:
                return "U+0301 must immediately follow a Russian vowel other than ё"
        elif char in "'\x60´’ʼ" or unicodedata.combining(char):
            return "use U+0301 for stress"
    for token in TOKEN.findall(text):
        plain = token.replace(ACUTE, "")
        if not (plain.islower() or plain.istitle() or plain.isupper()):
            return f"mixed case in {token!r}, use U+0301"
        lower = token.lower()
        if lower.count(ACUTE) > 1 or ("ё" in lower and ACUTE in lower):
            return f"multiple stresses in {token!r}"
        if require and ACUTE not in token and "ё" not in lower:
            if sum(c in VOWELS for c in lower) > 1:
                return f"missing U+0301 in {token!r}"
    return None


def audio_records(word):
    yield "words", word
    for kind in ("phrases", "examples"):
        for item in word[kind]:
            yield kind, item


def audio_path(kind, item):
    return f"audio/{kind}/{item['id']}.mp3"


def validate_units(units, *, strict_stress=False, raw_notes=False):
    """Check a batch before writing anything. Only enrichment accepts partial notes."""
    errors = []
    numbers, words, phrases, examples = set(), set(), set(), {}
    for unit in units:
        problems = [
            e for e in VALIDATOR.iter_errors(unit)
            if not (raw_notes and list(e.absolute_path)[2:3] == ["morphology"]
                    and len(e.absolute_path) > 3 and e.validator in ("required", "oneOf"))
        ]
        if problems:
            errors.extend(f"{e.json_path}: {e.message}" for e in problems)
            continue
        number = unit["unit_number"]
        if number in numbers:
            errors.append(f"duplicate unit_number {number}")
        numbers.add(number)
        for word in unit["words"]:
            wid = word["id"]
            if wid in words:
                errors.append(f"duplicate word_id {wid}")
            words.add(wid)
            if word["unit"] != number or not wid.startswith(f"u{number:02d}_"):
                errors.append(f"{wid}: expected unit {number} and matching id prefix")
            if not re.fullmatch(r"[а-яёА-ЯЁ]+(?:[ -][а-яёА-ЯЁ]+)*", word["lemma"]):
                errors.append(f"{wid}: lemma must use unstressed Cyrillic")
            if word["lemma_stressed"].replace(ACUTE, "") != word["lemma"]:
                errors.append(f"{wid}: lemma_stressed does not match lemma")
            if not word["meaning_zh"].strip():
                errors.append(f"{wid}: empty meaning_zh")
            morphology = word["morphology"]
            if morphology is not None and set(morphology) != {word["pos"]}:
                errors.append(f"{wid}: morphology must match pos or be null")
            for path, parent in forms(morphology):
                error = stress_error(parent[path[-1]], strict_stress or word["morphology_verified"])
                if error:
                    errors.append(f"{wid}.morphology.{'.'.join(path)}: {error}")
            for kind, record in audio_records(word):
                rid = record["id"]
                key = "lemma_stressed" if kind == "words" else "ru_stressed"
                error = stress_error(record[key])
                if error:
                    errors.append(f"{wid}.{kind}.{rid}.{key}: {error}")
                if record["audio_path"] not in (None, audio_path(kind, record)):
                    errors.append(f"{wid}: unexpected audio_path for {rid}")
                if kind == "phrases":
                    if rid in phrases:
                        errors.append(f"duplicate phrase_id {rid}")
                    phrases.add(rid)
                elif kind == "examples":
                    existing = examples.setdefault(rid, (number, record))
                    if existing != (number, record):
                        errors.append(f"conflicting example_id {rid}")
    if errors:
        raise ValueError("\n".join(errors))


def add_inputs(parser, directory="processed_dir"):
    parser.add_argument("files", type=Path, nargs="*", help="explicit JSON paths")
    parser.add_argument("--input-dir", type=Path, default=PATHS[directory])
    parser.add_argument("--unit", type=int, choices=range(1, 13), help="select a lesson")


def read_inputs(args):
    if args.files and args.unit is not None:
        raise ValueError("supply files or --unit, not both")
    pattern = f"unit_{args.unit:02d}.json" if args.unit else "unit_*.json"
    files = args.files or sorted(args.input_dir.glob(pattern))
    if not files:
        raise ValueError(f"no input matching {args.input_dir / pattern}")
    result = []
    for path in files:
        unit = read_json(path)
        if path.match("unit_*.json") and isinstance(unit, dict) and isinstance(unit.get("unit_number"), int):
            expected = f"unit_{unit['unit_number']:02d}.json"
            if path.name != expected:
                raise ValueError(f"{path}: unit_number requires {expected}")
        result.append(unit)
    return result


@contextmanager
def atomic_output(path: Path):
    """Publish only a complete file, including on Windows."""
    if path.resolve().is_relative_to(PATHS["raw_dir"].resolve()):
        raise ValueError(f"refusing to write into data/raw: {path}")
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, delete=False, suffix=path.suffix) as f:
        temp = Path(f.name)
    try:
        yield temp
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)


def review_report(lessons):
    lines = ["# 俄语词库人工复核清单", "",
             "自动生成的词形均保留待复核标记。重音栏只检查标记是否缺失，不能证明位置正确。",
             "缺项栏列出应有的整表或核心词形。短尾、等级、形动词和副动词等可能不适用的空值另列。",
             "单音节和含 ё 的词允许不加组合重音。", ""]
    for lesson in lessons:
        rows = []
        count = missing = unverified = 0
        for word in lesson["words"]:
            pos = word["pos"]
            table = (word["morphology"] or {}).get(pos)
            gaps, optional, unstressed = [], [], []
            if not table and pos in ("noun", "adj", "adv", "verb"):
                gaps.append(pos)
            if table:
                for path, parent in forms(table):
                    value = parent[path[-1]]
                    if stress_error(value):
                        unstressed.append(f"{'.'.join(path)} {value}")
                for key, entry in table.items():
                    if key in METADATA | {"aspect_pair"}:
                        continue
                    if entry is None:
                        optional.append(key)
                    elif isinstance(entry, dict):
                        for name, value in entry.items():
                            if value is None:
                                target = gaps if key in ("singular", "plural", "present_or_future",
                                                       "past", "imperative") else optional
                                target.append(f"{key}.{name}")
                            elif isinstance(value, dict):
                                gaps.extend(f"{key}.{name}.{k}" for k, v in value.items() if v is None)
            if not word["morphology_verified"] or gaps or unstressed:
                count += bool(unstressed)
                missing += len(unstressed)
                unverified += not word["morphology_verified"]
                state = "已核" if word["morphology_verified"] else "待核"
                if pos not in ("noun", "adj", "adv", "verb"):
                    optional.append("该词性无需词形表")
                cells = [word["lemma_stressed"], pos, word["id"], state,
                         "、".join(unstressed), "、".join(gaps), "、".join(optional)]
                rows.append("| " + " | ".join(cell or "—" for cell in cells) + " |")
        lines.extend([f"## 第 {lesson['unit_number']} 课", "",
                      f"共 {len(lesson['words'])} 词，{unverified} 词未核验，{count} 词共 {missing} 处缺重音。",
                      "", "| 词条 | 词性 | word_id | 状态 | 缺重音 | 缺核心形态 | 可空项 |",
                      "|---|---|---|---|---|---|---|", *rows, ""])
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    add_inputs(parser)
    parser.add_argument("--strict-stress", action="store_true",
                        help="require stress even on unverified generated forms")
    parser.add_argument("--report", type=Path, help="write a Markdown review list")
    args = parser.parse_args()
    try:
        units = read_inputs(args)
        validate_units(units, strict_stress=args.strict_stress)
        if args.report:
            with atomic_output(args.report) as temp:
                temp.write_text(review_report(units), encoding="utf-8")
    except (OSError, ValueError) as exc:
        parser.exit(1, f"{exc}\n")
    count = sum(len(u["words"]) for u in units)
    print(f"OK: {len(units)} unit(s), {count} words")


if __name__ == "__main__":
    main()
