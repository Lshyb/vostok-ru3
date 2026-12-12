"""Validate grammar guides JSON files (《大学俄语3》 + 《新编俄语语法（黄颖著）》)."""

from __future__ import annotations

import argparse
from pathlib import Path

from jsonschema import Draft202012Validator

if __package__:
    from . import validate_unit as units
else:
    import validate_unit as units

GRAMMAR_SCHEMA = units.read_json(units.ROOT / "schema/grammar_guides.schema.json")
GRAMMAR_VALIDATOR = Draft202012Validator(GRAMMAR_SCHEMA)


def validate_grammar_batches(batches: list[dict], *, require_stress: bool = True) -> None:
    errors: list[str] = []
    seen_units: set[int] = set()
    seen_ids: set[str] = set()

    for batch in batches:
        problems = list(GRAMMAR_VALIDATOR.iter_errors(batch))
        if problems:
            errors.extend(f"{e.json_path}: {e.message}" for e in problems)
            continue
        unit_num = batch["unit_number"]
        if unit_num in seen_units:
            errors.append(f"duplicate unit_number {unit_num}")
        seen_units.add(unit_num)
        for topic in batch["topics"]:
            tid = topic["id"]
            if tid in seen_ids:
                errors.append(f"duplicate topic id {tid}")
            seen_ids.add(tid)
            if topic["unit"] != unit_num or not tid.startswith(f"u{unit_num:02d}_"):
                errors.append(f"{tid}: expected unit {unit_num} and matching id prefix")
            for idx, ex in enumerate(topic["examples"]):
                err = units.stress_error(ex["ru_stressed"], require=require_stress)
                if err:
                    errors.append(f"{tid}.examples[{idx}].ru_stressed: {err}")

    if errors:
        raise ValueError("\n".join(errors))


def read_grammar_inputs(input_dir: Path, unit: int | None = None, files: list[Path] | None = None) -> list[dict]:
    if files and unit is not None:
        raise ValueError("supply files or --unit, not both")
    pattern = f"grammar_unit_{unit:02d}.json" if unit else "grammar_unit_*.json"
    paths = files or sorted(input_dir.glob(pattern))
    if not paths:
        raise ValueError(f"no grammar guide input matching {input_dir / pattern}")
    batches = []
    for path in paths:
        batch = units.read_json(path)
        if path.match("grammar_unit_*.json") and isinstance(batch, dict) and isinstance(batch.get("unit_number"), int):
            expected = f"grammar_unit_{batch['unit_number']:02d}.json"
            if path.name != expected:
                raise ValueError(f"{path}: unit_number requires {expected}")
        batches.append(batch)
    return batches


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="*", help="explicit grammar_unit_XX.json paths")
    parser.add_argument("--input-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--unit", type=int, choices=range(1, 13))
    args = parser.parse_args()
    try:
        batches = read_grammar_inputs(args.input_dir, args.unit, args.files or None)
        validate_grammar_batches(batches)
    except (OSError, ValueError) as exc:
        parser.exit(1, f"{exc}\n")
    total = sum(len(b["topics"]) for b in batches)
    print(f"OK: {len(batches)} grammar guide file(s), {total} topics")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
