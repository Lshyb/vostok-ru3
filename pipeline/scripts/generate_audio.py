"""Synthesize MP3s from processed units (and optional exam drills) while preserving official studio WAV slices."""

from __future__ import annotations

import argparse
import asyncio
import hashlib
import shutil
from pathlib import Path

import edge_tts

if __package__:
    from . import validate_exam_drills as drills_mod
    from . import validate_unit as units
else:
    import validate_exam_drills as drills_mod
    import validate_unit as units


def tts_text(text: str) -> str:
    """Strip combining acute U+0301 before Edge TTS so Cyrillic words are not split into broken tokens."""
    overrides = units.CONFIG.get("tts_overrides", {})
    if text in overrides:
        return overrides[text]
    return text.replace(units.ACUTE, "")


def audio_jobs(lessons, drill_batches=None):
    voices = units.CONFIG["tts"]
    jobs = {}
    for lesson in lessons:
        for word in lesson["words"]:
            for kind, item in units.audio_records(word):
                voice = voices["word_voice"]
                if kind == "examples" and item["speaker_gender"] is not None:
                    role = "male" if item["speaker_gender"] == "m" else "female"
                    voice = voices[f"dialogue_{role}_voice"]
                raw_text = item["lemma_stressed" if kind == "words" else "ru_stressed"]
                jobs[units.audio_path(kind, item)] = (tts_text(raw_text), voice)
    for batch in drill_batches or []:
        for drill in batch["drills"]:
            explicit = drill.get("audio_path")
            if explicit and explicit.startswith(("audio/phrases/", "audio/examples/")):
                continue
            jobs[drills_mod.drill_audio_path(drill)] = (
                tts_text(drill["answer_ru_stressed"]),
                voices["word_voice"],
            )
    return jobs


def fingerprint(path, text, voice):
    digest = hashlib.sha256(f"v2\0{voice}\0{text}\0".encode())
    digest.update(path.read_bytes())
    return digest.hexdigest()


async def generate(
    lessons,
    audio_dir: Path,
    assets_dir: Path,
    *,
    jobs=4,
    force=False,
    force_overwrite_official=False,
    drill_batches=None,
):
    if jobs < 1:
        raise ValueError("--jobs must be positive")
    units.validate_units(lessons)
    if drill_batches:
        drills_mod.validate_drills_batch(drill_batches)
    queue = audio_jobs(lessons, drill_batches)
    limit = asyncio.Semaphore(jobs)

    async def synthesize(relative, text, voice):
        source = audio_dir / Path(relative).relative_to("audio")
        target = assets_dir / relative
        stamp = source.with_suffix(".sha256")
        official_marker = source.with_suffix(".official.json")

        async with limit:
            is_official = (
                not force_overwrite_official
                and official_marker.is_file()
                and source.is_file()
                and source.stat().st_size > 0
            )
            if is_official:
                if not target.exists() or source.read_bytes() != target.read_bytes():
                    with units.atomic_output(target) as temp:
                        shutil.copyfile(source, temp)
                return False

            cached = (
                not force
                and source.is_file()
                and source.stat().st_size
                and stamp.is_file()
                and stamp.read_text(encoding="ascii") == fingerprint(source, text, voice)
            )
            if not cached:
                with units.atomic_output(source) as temp:
                    try:
                        await edge_tts.Communicate(text, voice).save(str(temp))
                    except (edge_tts.exceptions.EdgeTTSException, TimeoutError):
                        await asyncio.sleep(3)
                        await edge_tts.Communicate(text, voice).save(str(temp))
                    if not temp.stat().st_size:
                        raise ValueError("empty audio stream")
                with units.atomic_output(stamp) as temp:
                    temp.write_text(fingerprint(source, text, voice), encoding="ascii")
            if not target.exists() or source.read_bytes() != target.read_bytes():
                with units.atomic_output(target) as temp:
                    shutil.copyfile(source, temp)
            return not cached

    results = await asyncio.gather(
        *(synthesize(path, *job) for path, job in queue.items()), return_exceptions=True
    )
    errors = [
        f"{path}: {type(result).__name__}: {str(result).split('?')[0]}"
        for path, result in zip(queue, results)
        if isinstance(result, BaseException)
    ]
    if errors:
        raise RuntimeError("\n".join(errors))
    return sum(results), len(queue)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    units.add_inputs(parser)
    parser.add_argument("--audio-dir", type=Path, default=units.PATHS["audio_dir"])
    parser.add_argument("--assets-dir", type=Path, default=units.PATHS["android_assets_dir"])
    parser.add_argument("--drills-dir", type=Path, default=units.PATHS["raw_dir"])
    parser.add_argument("--include-drills", action="store_true",
                        help="also synthesize audio for exam_unit_*.json")
    parser.add_argument("--jobs", type=int, default=4)
    parser.add_argument("--force", action="store_true", help="regenerate cached TTS recordings")
    parser.add_argument("--force-overwrite-official", action="store_true",
                        help="overwrite sliced official WAV studio clips with TTS")
    args = parser.parse_args()
    try:
        lessons = units.read_inputs(args)
        drill_batches = None
        if args.include_drills:
            pattern = f"exam_unit_{args.unit:02d}.json" if args.unit else "exam_unit_*.json"
            drill_files = sorted(args.drills_dir.glob(pattern))
            if drill_files:
                drill_batches = [units.read_json(p) for p in drill_files]
        made, total = asyncio.run(
            generate(
                lessons,
                args.audio_dir,
                args.assets_dir,
                jobs=args.jobs,
                force=args.force,
                force_overwrite_official=args.force_overwrite_official,
                drill_batches=drill_batches,
            )
        )
    except (OSError, ValueError, RuntimeError) as exc:
        parser.exit(1, f"{exc}\n")
    print(f"{made} generated, {total - made} cached/official, {total} MP3s synced")


if __name__ == "__main__":
    main()
