"""Render pages from the scanned Russian textbook PDF into images for multimodal OCR."""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import pymupdf


REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_CONFIG = REPO_ROOT / "pipeline" / "config.json"


def load_config(config_path: Path) -> dict:
    if not config_path.exists():
        return {}
    return json.loads(config_path.read_text(encoding="utf-8"))


def resolve_repo_path(path_str: str) -> Path:
    path = Path(path_str)
    if path.is_absolute():
        return path
    return REPO_ROOT / path


def parse_page_spec(spec: str, total_pages: int) -> list[int]:
    pages: list[int] = []
    for part in spec.split(","):
        part = part.strip()
        if not part:
            continue
        if "-" in part:
            start_s, end_s = part.split("-", 1)
            start_p = int(start_s)
            end_p = int(end_s)
            if start_p < 1 or end_p > total_pages or start_p > end_p:
                raise ValueError(f"Invalid page range '{part}' for {total_pages}-page PDF.")
            pages.extend(range(start_p, end_p + 1))
        else:
            page_num = int(part)
            if page_num < 1 or page_num > total_pages:
                raise ValueError(f"Page {page_num} out of bounds (1..{total_pages}).")
            pages.append(page_num)
    return sorted(set(pages))


def render_pages(
    pdf_path: Path,
    out_dir: Path,
    page_numbers: list[int],
    dpi: int,
    img_format: str,
    jpg_quality: int,
) -> list[Path]:
    out_dir.mkdir(parents=True, exist_ok=True)
    doc = pymupdf.open(pdf_path)
    zoom = dpi / 72.0
    matrix = pymupdf.Matrix(zoom, zoom)
    written: list[Path] = []

    try:
        for page_num in page_numbers:
            if page_num < 1 or page_num > len(doc):
                raise ValueError(f"Page {page_num} out of range (1..{len(doc)}).")
            page = doc[page_num - 1]
            pix = page.get_pixmap(matrix=matrix, alpha=False)
            ext = "jpg" if img_format == "jpg" else "png"
            out_file = out_dir / f"page_{page_num:03d}.{ext}"
            if ext == "jpg":
                pix.save(str(out_file), jpg_quality=jpg_quality)
            else:
                pix.save(str(out_file))
            written.append(out_file)
    finally:
        doc.close()

    return written


def main() -> int:
    config = load_config(DEFAULT_CONFIG)
    default_pdf = config.get("textbook_pdf", "")
    default_dpi = int(config.get("render_dpi", 180))
    default_out = config.get("paths", {}).get("pages_dir", "data/pages")

    parser = argparse.ArgumentParser(
        description="Render scanned textbook PDF pages into zero-padded JPG/PNG images."
    )
    parser.add_argument(
        "--pdf",
        default=default_pdf,
        help="Path to textbook PDF (defaults to pipeline/config.json textbook_pdf).",
    )
    parser.add_argument(
        "--start",
        type=int,
        default=None,
        help="1-based start PDF page number.",
    )
    parser.add_argument(
        "--end",
        type=int,
        default=None,
        help="1-based inclusive end PDF page number.",
    )
    parser.add_argument(
        "--pages",
        default=None,
        help="Optional comma-separated pages/ranges, e.g. '1-12,260,270'. Overrides --start/--end.",
    )
    parser.add_argument(
        "--dpi",
        type=int,
        default=default_dpi,
        help=f"Render DPI (default: {default_dpi}).",
    )
    parser.add_argument(
        "--out",
        default=default_out,
        help=f"Output directory (default: {default_out}).",
    )
    parser.add_argument(
        "--format",
        choices=("jpg", "png"),
        default="jpg",
        help="Output image format (default: jpg).",
    )
    parser.add_argument(
        "--quality",
        type=int,
        default=88,
        help="JPEG quality 1-100 when --format=jpg (default: 88).",
    )

    args = parser.parse_args()
    if not args.pdf:
        parser.error("--pdf is required when pipeline/config.json has no textbook_pdf.")

    pdf_path = resolve_repo_path(args.pdf)
    if not pdf_path.exists():
        parser.error(f"PDF not found: {pdf_path}")

    doc = pymupdf.open(pdf_path)
    total_pages = len(doc)
    doc.close()

    if args.pages:
        page_numbers = parse_page_spec(args.pages, total_pages)
    else:
        start_p = args.start if args.start is not None else 1
        end_p = args.end if args.end is not None else start_p
        if start_p < 1 or end_p > total_pages or start_p > end_p:
            parser.error(f"Invalid --start/--end ({start_p}..{end_p}) for {total_pages}-page PDF.")
        page_numbers = list(range(start_p, end_p + 1))

    out_dir = resolve_repo_path(args.out)
    written = render_pages(
        pdf_path=pdf_path,
        out_dir=out_dir,
        page_numbers=page_numbers,
        dpi=args.dpi,
        img_format=args.format,
        jpg_quality=args.quality,
    )
    print(f"Rendered {len(written)} page(s) to {out_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
