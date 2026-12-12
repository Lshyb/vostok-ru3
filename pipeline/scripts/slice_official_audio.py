"""Slice and align official textbook WAV studio audio to words and dialogue/text examples."""

from __future__ import annotations

import argparse
import json
import re
import shutil
import wave
from difflib import SequenceMatcher
from functools import cache
from pathlib import Path

import lameenc
import numpy as np
import pymorphy3
from faster_whisper import WhisperModel

if __package__:
    from . import validate_unit as units
else:
    import validate_unit as units

UNIT_FOLDERS = {
    1: "第一课音频",
    2: "第二课音频",
    3: "第三课音频",
    4: "第四课音频",
    5: "第五课音频",
    6: "第六课音频",
    7: "第七课音频",
    8: "第八课音频",
    9: "第九课音频",
    10: "第十课音频",
    11: "第十一课音频",
    12: "第十二课音频",
}

CYR_RE = re.compile(r"[а-яё]+")

HEADER_PHRASES = (
    "новые слова",
    "нобые слова",
    "новые слаба",
    "новые словы",
)


@cache
def _morph() -> pymorphy3.MorphAnalyzer:
    return pymorphy3.MorphAnalyzer(lang="ru")


@cache
def _normal_forms(token: str) -> set[str]:
    forms = {token}
    for p in _morph().parse(token)[:3]:
        forms.add(p.normal_form.replace("ё", "е"))
    return forms


def clean_tokens(text: str) -> list[str]:
    plain = text.replace(units.ACUTE, "").lower().replace("ё", "е")
    return CYR_RE.findall(plain)


def clean_str(text: str) -> str:
    return " ".join(clean_tokens(text))


def is_header_announcement(toks: list[str]) -> bool:
    if not toks:
        return True
    joined = " ".join(toks)
    if any(SequenceMatcher(None, joined, h).ratio() >= 0.58 for h in HEADER_PHRASES):
        return True
    if "новые" in toks and any(t in toks for t in ("слова", "слаба", "словы")):
        return True
    if toks[0] in ("урок", "диалог", "текст") and len(toks) <= 3:
        return True
    return False


def match_vocab_segment(
    transcript: str,
    lesson_words: list[dict],
    already_matched: set[str],
    *,
    is_first_segment: bool = False,
) -> tuple[dict | None, float]:
    """Match a single Whisper-transcribed vocab WAV segment against unmatched unit words."""
    toks = clean_tokens(transcript)
    if not toks or is_header_announcement(toks):
        return None, 0.0
    if is_first_segment and len(toks) == 2 and SequenceMatcher(None, " ".join(toks), "новые слова").ratio() >= 0.50:
        return None, 0.0

    spoken_joined = " ".join(toks)
    spoken_candidates: list[str] = [spoken_joined]
    for n in (1, 2, 3):
        if len(toks) >= n:
            for i in range(len(toks) - n + 1):
                spoken_candidates.append(" ".join(toks[i : i + n]))
    spoken_candidates = list(dict.fromkeys(spoken_candidates))
    spoken_normals = set()
    for t in toks:
        if len(t) >= 3:
            spoken_normals.update(_normal_forms(t))

    best_score = 0.0
    best_word = None

    for word in lesson_words:
        if word["id"] in already_matched:
            continue
        cand = clean_str(word["lemma"])
        if not cand:
            continue
        if cand == spoken_joined or (len(cand) >= 3 and " " not in cand and cand in toks):
            score = 1.0
        elif " " not in cand and len(cand) >= 3 and cand in spoken_normals:
            score = 0.95
        else:
            score = max(SequenceMatcher(None, cand, s).ratio() for s in spoken_candidates)
        if score > best_score:
            best_score = score
            best_word = word

    if best_word and best_score >= 0.78:
        return best_word, best_score
    return None, best_score


def load_wav_pcm16(path: Path) -> tuple[int, int, bytes]:
    with wave.open(str(path), "rb") as w:
        ch = w.getnchannels()
        sw = w.getsampwidth()
        sr = w.getframerate()
        nframes = w.getnframes()
        if sw != 2:
            raise ValueError(f"{path}: expected 16-bit PCM WAV, got {sw*8}-bit")
        raw = w.readframes(nframes)
    return ch, sr, raw


def to_mono_float16k(raw: bytes, ch: int, sr: int) -> np.ndarray:
    samples = np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768.0
    if ch > 1:
        samples = samples.reshape(-1, ch).mean(axis=1)
    if sr != 16000:
        target_len = int(len(samples) * 16000 / sr)
        x_old = np.linspace(0.0, 1.0, len(samples), endpoint=False)
        x_new = np.linspace(0.0, 1.0, target_len, endpoint=False)
        samples = np.interp(x_new, x_old, samples).astype(np.float32)
    return samples


def encode_mp3_slice(raw: bytes, ch: int, sr: int, start_s: float, end_s: float) -> bytes:
    nframes = len(raw) // (ch * 2)
    s_idx = max(0, int((start_s - 0.06) * sr))
    e_idx = min(nframes, int((end_s + 0.08) * sr))
    if e_idx <= s_idx:
        raise ValueError("empty audio slice")
    arr = np.frombuffer(raw, dtype=np.int16).reshape(nframes, ch)[s_idx:e_idx]
    if ch > 1:
        mono = arr.mean(axis=1).astype(np.int16)
    else:
        mono = arr[:, 0].copy()
    # Apply gentle 10ms fade-in/out to prevent boundary clicks
    fade = min(int(sr * 0.01), len(mono) // 4)
    if fade > 0:
        ramp = np.linspace(0.0, 1.0, fade, dtype=np.float32)
        mono[:fade] = (mono[:fade].astype(np.float32) * ramp).astype(np.int16)
        mono[-fade:] = (mono[-fade:].astype(np.float32) * ramp[::-1]).astype(np.int16)
    enc = lameenc.Encoder()
    enc.set_bit_rate(64)
    enc.set_in_sample_rate(sr)
    enc.set_channels(1)
    enc.set_quality(2)
    return enc.encode(mono.tobytes()) + enc.flush()


def find_speech_segments(mono_16k: np.ndarray, min_silence_s: float = 0.40) -> list[tuple[float, float]]:
    step = 320  # 20ms at 16kHz
    n_steps = len(mono_16k) // step
    if n_steps == 0:
        return []
    frames = mono_16k[: n_steps * step].reshape(n_steps, step)
    rms = np.sqrt(np.mean(frames * frames, axis=1))
    peak = float(np.max(rms)) if len(rms) else 0.0
    if peak <= 1e-5:
        return []
    noise_floor = float(np.percentile(rms, 20))
    thresh = max(noise_floor * 3.5, peak * 0.022)
    min_sil_steps = max(5, int(min_silence_s / 0.02))

    segs: list[tuple[float, float]] = []
    in_seg = False
    seg_start = 0
    sil = 0
    for i, val in enumerate(rms):
        if val > thresh:
            if not in_seg:
                in_seg = True
                seg_start = i
            sil = 0
        elif in_seg:
            sil += 1
            if sil >= min_sil_steps:
                end_i = i - sil
                if (end_i - seg_start) * 0.02 >= 0.22:
                    segs.append((seg_start * 0.02, end_i * 0.02))
                in_seg = False
    if in_seg:
        end_i = n_steps
        if (end_i - seg_start) * 0.02 >= 0.22:
            segs.append((seg_start * 0.02, end_i * 0.02))
    return segs


def save_official_clip(
    audio_dir: Path,
    assets_dir: Path,
    rel_path: str,
    mp3_bytes: bytes,
    meta: dict,
) -> None:
    source = audio_dir / Path(rel_path).relative_to("audio")
    target = assets_dir / rel_path
    marker = source.with_suffix(".official.json")
    with units.atomic_output(source) as temp:
        temp.write_bytes(mp3_bytes)
    with units.atomic_output(marker) as temp:
        temp.write_text(json.dumps(meta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    with units.atomic_output(target) as temp:
        shutil.copyfile(source, temp)


def find_unit_wavs(folder: Path) -> dict[str, Path | None]:
    wavs = list(folder.glob("*.wav"))
    found: dict[str, Path | None] = {
        "dlg_vocab": None,
        "txt_vocab": None,
        "dlg_1": None,
        "dlg_2": None,
        "text": None,
    }
    for p in wavs:
        n = p.name
        if "对话生词" in n or "对话单词" in n:
            found["dlg_vocab"] = p
        elif "课文生词" in n or "课文单词" in n:
            found["txt_vocab"] = p
        elif "对话1" in n:
            found["dlg_1"] = p
        elif "对话2" in n:
            found["dlg_2"] = p
        elif "课文" in n:
            found["text"] = p
    return found


def align_vocab_wav(
    model: WhisperModel,
    wav_path: Path,
    lesson_words: list[dict],
    audio_dir: Path,
    assets_dir: Path,
    already_matched: set[str],
) -> tuple[int, list[str]]:
    ch, sr, raw = load_wav_pcm16(wav_path)
    mono = to_mono_float16k(raw, ch, sr)
    segs = find_speech_segments(mono, min_silence_s=0.38)
    matched_count = 0
    unmatched_notes: list[str] = []

    for idx, (s_sec, e_sec) in enumerate(segs):
        s_16 = max(0, int((s_sec - 0.04) * 16000))
        e_16 = min(len(mono), int((e_sec + 0.06) * 16000))
        clip_16k = mono[s_16:e_16]
        if len(clip_16k) < 1600:
            continue
        segments_iter, _ = model.transcribe(
            clip_16k,
            language="ru",
            beam_size=4,
            vad_filter=False,
            condition_on_previous_text=False,
        )
        transcript = " ".join(seg.text for seg in segments_iter).strip()
        best_word, best_score = match_vocab_segment(
            transcript, lesson_words, already_matched, is_first_segment=(idx == 0)
        )

        if best_word is not None:
            rel = units.audio_path("words", best_word)
            mp3_bytes = encode_mp3_slice(raw, ch, sr, s_sec, e_sec)
            save_official_clip(
                audio_dir,
                assets_dir,
                rel,
                mp3_bytes,
                {
                    "source": "official_wav",
                    "wav": wav_path.name,
                    "start_s": round(s_sec, 3),
                    "end_s": round(e_sec, 3),
                    "whisper_text": transcript,
                    "score": round(best_score, 3),
                },
            )
            already_matched.add(best_word["id"])
            matched_count += 1
        else:
            unmatched_notes.append(
                f"{wav_path.name}#{idx+1} [{s_sec:.2f}-{e_sec:.2f}s]: {transcript!r} (best_score={best_score:.2f})"
            )

    return matched_count, unmatched_notes


def align_passage_wav(
    model: WhisperModel,
    wav_path: Path,
    examples: list[dict],
    audio_dir: Path,
    assets_dir: Path,
    already_matched: set[str],
) -> int:
    ch, sr, raw = load_wav_pcm16(wav_path)
    mono = to_mono_float16k(raw, ch, sr)
    segments_iter, _ = model.transcribe(
        mono,
        language="ru",
        beam_size=4,
        word_timestamps=True,
        vad_filter=False,
    )
    stream_words: list[tuple[str, float, float]] = []
    for seg in segments_iter:
        for w in seg.words or []:
            toks = clean_tokens(w.word)
            for t in toks:
                stream_words.append((t, w.start, w.end))
    if not stream_words:
        return 0

    stream_toks = [t for t, _, _ in stream_words]
    matched = 0
    for ex in examples:
        if ex["id"] in already_matched:
            continue
        target_toks = clean_tokens(ex["ru_stressed"])
        if len(target_toks) < 2:
            continue
        win = len(target_toks)
        best_ratio = 0.0
        best_span = None
        max_start = max(1, len(stream_toks) - max(1, win // 2))
        for start_i in range(max_start):
            if stream_toks[start_i] != target_toks[0] and (
                start_i + 1 >= len(stream_toks) or stream_toks[start_i + 1] != target_toks[0]
            ):
                if SequenceMatcher(None, stream_toks[start_i], target_toks[0]).ratio() < 0.75:
                    continue
            end_i = min(len(stream_toks), start_i + win + 2)
            cand_toks = stream_toks[start_i:end_i]
            ratio = SequenceMatcher(None, target_toks, cand_toks).ratio()
            if ratio > best_ratio:
                best_ratio = ratio
                best_span = (start_i, min(end_i - 1, start_i + win - 1))

        if best_span and best_ratio >= 0.74:
            s_i, e_i = best_span
            s_sec = stream_words[s_i][1]
            e_sec = stream_words[e_i][2]
            if e_sec > s_sec:
                rel = units.audio_path("examples", ex)
                mp3_bytes = encode_mp3_slice(raw, ch, sr, s_sec, e_sec)
                save_official_clip(
                    audio_dir,
                    assets_dir,
                    rel,
                    mp3_bytes,
                    {
                        "source": "official_wav",
                        "wav": wav_path.name,
                        "start_s": round(s_sec, 3),
                        "end_s": round(e_sec, 3),
                        "score": round(best_ratio, 3),
                    },
                )
                already_matched.add(ex["id"])
                matched += 1
    return matched


def process_units(
    lessons: list[dict],
    official_root: Path,
    audio_dir: Path,
    assets_dir: Path,
    model_size: str,
    report_path: Path | None,
    *,
    words_only: bool = False,
) -> None:
    model = WhisperModel(model_size, device="cpu", compute_type="int8")
    report_lines = ["# 官方原版录音切分对齐报告", ""]

    for lesson in lessons:
        u_num = lesson["unit_number"]
        folder_name = UNIT_FOLDERS.get(u_num)
        folder = official_root / folder_name if folder_name else None
        if not folder or not folder.is_dir():
            report_lines.append(f"## 第 {u_num} 课：未找到官方音频目录")
            continue

        wavs = find_unit_wavs(folder)
        matched_words: set[str] = set()
        matched_examples: set[str] = set()
        unmatched_all: list[str] = []

        for key in ("dlg_vocab", "txt_vocab"):
            if wavs[key]:
                _, notes = align_vocab_wav(
                    model, wavs[key], lesson["words"], audio_dir, assets_dir, matched_words
                )
                unmatched_all.extend(notes)

        unique_examples: list[dict] = []
        seen_ex = set()
        for w in lesson["words"]:
            for ex in w["examples"]:
                if ex["id"] not in seen_ex:
                    seen_ex.add(ex["id"])
                    unique_examples.append(ex)

        dlg_examples = [e for e in unique_examples if e["source"] == "dialogue"]
        txt_examples = [e for e in unique_examples if e["source"] == "text"]
        if not words_only:
            for key in ("dlg_1", "dlg_2"):
                if wavs[key] and dlg_examples:
                    align_passage_wav(model, wavs[key], dlg_examples, audio_dir, assets_dir, matched_examples)
            if wavs["text"] and txt_examples:
                align_passage_wav(model, wavs["text"], txt_examples, audio_dir, assets_dir, matched_examples)
        else:
            for ex in dlg_examples + txt_examples:
                if (audio_dir / "examples" / f"{ex['id']}.official.json").is_file():
                    matched_examples.add(ex["id"])

        total_w = len(lesson["words"])
        total_dlg_txt = len(dlg_examples) + len(txt_examples)
        summary = (
            f"Unit {u_num}: official words {len(matched_words)}/{total_w}, "
            f"official dialogue/text examples {len(matched_examples)}/{total_dlg_txt}"
        )
        print(summary)
        report_lines.append(f"## 第 {u_num} 课")
        report_lines.append(f"- 官方录音命中单词：**{len(matched_words)} / {total_w}**")
        report_lines.append(f"- 官方录音命中对话/课文例句：**{len(matched_examples)} / {total_dlg_txt}**")
        if unmatched_all:
            report_lines.append(f"- 未自动高置信匹配的切片（已交由修复版 edge-tts 兜底）：{len(unmatched_all)} 条")
            for note in unmatched_all[:15]:
                report_lines.append(f"  - {note}")
        report_lines.append("")

    if report_path:
        with units.atomic_output(report_path) as temp:
            temp.write_text("\n".join(report_lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    units.add_inputs(parser)
    parser.add_argument(
        "--official-dir",
        type=Path,
        default=Path(units.CONFIG.get("official_audio_dir", "")),
    )
    parser.add_argument("--audio-dir", type=Path, default=units.PATHS["audio_dir"])
    parser.add_argument("--assets-dir", type=Path, default=units.PATHS["android_assets_dir"])
    parser.add_argument("--model", default="small", help="faster-whisper model size (default: small)")
    parser.add_argument("--words-only", action="store_true", help="only align vocab WAVs; keep existing example clips")
    parser.add_argument(
        "--report",
        type=Path,
        default=units.PATHS["processed_dir"] / "audio_audit.md",
    )
    args = parser.parse_args()

    try:
        lessons = units.read_inputs(args)
        units.validate_units(lessons)
        if not args.official_dir.is_dir():
            raise ValueError(f"official audio dir not found: {args.official_dir}")
        process_units(
            lessons,
            args.official_dir,
            args.audio_dir,
            args.assets_dir,
            args.model,
            args.report,
            words_only=args.words_only,
        )
    except (OSError, ValueError) as exc:
        parser.exit(1, f"{exc}\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
