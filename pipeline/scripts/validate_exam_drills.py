"""Validate exam drills JSON files (短语翻译 / 填空 / 造句 / 连词成句 / 俄译汉 / 汉译俄)."""

from __future__ import annotations

import argparse
import re
from pathlib import Path

from jsonschema import Draft202012Validator

if __package__:
    from . import validate_unit as units
else:
    import validate_unit as units

DRILL_SCHEMA = units.read_json(units.ROOT / "schema/exam_drills.schema.json")
DRILL_VALIDATOR = Draft202012Validator(DRILL_SCHEMA)
ALLOWED_REUSED_AUDIO_RE = re.compile(r"^audio/(drills|phrases|examples)/[a-z0-9_]+\.mp3$")


def drill_audio_path(drill: dict) -> str:
    return f"audio/drills/{drill['id']}.mp3"


def is_valid_drill_audio_path(drill: dict) -> bool:
    audio = drill["audio_path"]
    if audio is None or audio == drill_audio_path(drill):
        return True
    return bool(ALLOWED_REUSED_AUDIO_RE.fullmatch(audio))


def validate_drills_batch(batches: list[dict], *, require_stress: bool = True) -> None:
    errors: list[str] = []
    seen_units: set[int] = set()
    seen_ids: set[str] = set()

    for batch in batches:
        problems = list(DRILL_VALIDATOR.iter_errors(batch))
        if problems:
            errors.extend(f"{e.json_path}: {e.message}" for e in problems)
            continue
        unit_num = batch["unit_number"]
        if unit_num in seen_units:
            errors.append(f"duplicate unit_number {unit_num}")
        seen_units.add(unit_num)
        for drill in batch["drills"]:
            did = drill["id"]
            if did in seen_ids:
                errors.append(f"duplicate drill_id {did}")
            seen_ids.add(did)
            if drill["unit"] != unit_num or not did.startswith(f"u{unit_num:02d}_"):
                errors.append(f"{did}: expected unit {unit_num} and matching id prefix")
            if not is_valid_drill_audio_path(drill):
                errors.append(f"{did}: unexpected audio_path {drill['audio_path']!r}")
            err = units.stress_error(drill["answer_ru_stressed"], require=require_stress)
            if err:
                errors.append(f"{did}.answer_ru_stressed: {err}")

    if errors:
        raise ValueError("\n".join(errors))


def read_drill_inputs(input_dir: Path, unit: int | None = None, files: list[Path] | None = None) -> list[dict]:
    if files and unit is not None:
        raise ValueError("supply files or --unit, not both")
    pattern = f"exam_unit_{unit:02d}.json" if unit else "exam_unit_*.json"
    paths = files or sorted(input_dir.glob(pattern))
    if not paths:
        raise ValueError(f"no exam drill input matching {input_dir / pattern}")
    batches = []
    for path in paths:
        batch = units.read_json(path)
        if path.match("exam_unit_*.json") and isinstance(batch, dict) and isinstance(batch.get("unit_number"), int):
            expected = f"exam_unit_{batch['unit_number']:02d}.json"
            if path.name != expected:
                raise ValueError(f"{path}: unit_number requires {expected}")
        batches.append(batch)
    return batches


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="*", help="explicit exam_unit_XX.json paths")
    parser.add_argument("--input-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--unit", type=int, choices=range(1, 13))
    args = parser.parse_args()
    try:
        batches = read_drill_inputs(args.input_dir, args.unit, args.files or None)
        validate_drills_batch(batches)
    except (OSError, ValueError) as exc:
        parser.exit(1, f"{exc}\n")
    total = sum(len(b["drills"]) for b in batches)
    print(f"OK: {len(batches)} exam drill file(s), {total} drills")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
