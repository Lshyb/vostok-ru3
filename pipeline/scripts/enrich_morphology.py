"""Expand textbook notes with OpenCorpora paradigms and optional offline stress data."""

from __future__ import annotations

import argparse
import gzip
import json
import re
import sys
from copy import deepcopy
from functools import cache
from pathlib import Path

import pymorphy3

if __package__:
    from . import validate_unit as units
else:
    import validate_unit as units

CASES = dict(nom="nomn", gen="gent", dat="datv", acc="accs", ins="ablt", pre="loct")
GENDERS = {"m": ("sing", "masc"), "f": ("sing", "femn"),
           "n": ("sing", "neut"), "pl": ("plur",)}
NUMBERS = {"sg": "sing", "pl": "plur"}
ASPECTS = {"impf": "impf", "pf": "perf"}
STRESS_DIR = units.ROOT / "pipeline/.venv"


@cache
def analyzer():
    return pymorphy3.MorphAnalyzer(lang="ru")


def parses(lemma, *tags):
    """Do not generate full tables from the analyzer's unknown-word guesses."""
    return [p for p in analyzer().parse(lemma) if p.is_known and set(tags) in p.tag]


def form(lexeme, *tags):
    # Exact tag matches prevent inflect() falling back to a different case or POS.
    wanted = set(tags)
    excluded = {"Arch", "Infr", "Erro", "Cmp2"}
    if "Abbr" not in wanted:
        excluded.add("Abbr")
    matches = [p for p in lexeme if wanted <= p.tag.grammemes
               and not p.tag.grammemes.intersection(excluded)]
    if not matches:
        return None
    best = min(matches, key=lambda p: (
        "Supr" in p.tag and p.word.startswith("наи"),
        bool(p.tag.grammemes.intersection({"V-ej", "V-sh", "Litr"})),
    ))
    return best.word


def by_gender(lexeme, *tags):
    return {key: form(lexeme, *tags, *gender) for key, gender in GENDERS.items()}


def noun(lemma, notes):
    candidates = parses(lemma, "NOUN", "nomn")
    for p in candidates:
        # Textbook entries such as волосы use a plural headword even when
        # the dictionary also supplies a singular paradigm.
        plural_head = "plur" in p.tag and notes.get("gender") == "pl"
        gender = {"masc": "m", "femn": "f", "neut": "n"}.get(p.tag.gender)
        if "Pltm" in p.tag or plural_head:
            gender = "pl"
        animacy = {"anim": "animate", "inan": "inanimate"}.get(p.tag.animacy)
        if not gender or not animacy:
            continue
        if notes.get("gender", gender) != gender or notes.get("animacy", animacy) != animacy:
            continue
        lexeme = p.lexeme
        result = dict(gender=gender, animacy=animacy, indeclinable="Fixd" in p.tag)
        # A lexicalized abbreviation (вуз) can decline. Fixed initialisms
        # such as СМИ should not produce a quiz with six identical answers.
        extra = ("Abbr",) if "Abbr" in p.tag and "Fixd" not in p.tag else ()
        for name, number in (("singular", "sing"), ("plural", "plur")):
            table = {k: form(lexeme, "NOUN", number, v, *extra) for k, v in CASES.items()}
            result[name] = table if any(table.values()) else None
        return result
    return None


def degrees(lexeme, stressed, *, adverb=False):
    comparative = form(lexeme, "COMP")
    superlative = form(lexeme, "ADJF", "Supr", "masc", "sing", "nomn")
    if adverb:
        # The adjectival superlative itself cannot fill an adverb slot.
        candidate = superlative[:-2] + "е" if superlative and superlative.endswith("ший") else None
        superlative = candidate if candidate and parses(candidate, "ADVB") else None
    gradable = bool(comparative or superlative)
    prefix = "наибо́лее" if adverb else "са́мый"
    return {
        "comparative": {"simple": comparative,
                        "compound": f"бо́лее {stressed}" if gradable else None},
        "superlative": {"simple": superlative,
                        "compound": f"{prefix} {stressed}" if gradable else None},
    }


def adjective(lemma, stressed):
    head = ("masc", "sing", "nomn")
    candidates = parses(lemma, "ADJF", *head)
    prefix = ""
    if not candidates:
        # The textbook also labels attributive participles as adjectives.
        candidates = parses(lemma, "PRTF", *head)
    if not candidates:
        # Relative compounds use the dictionary head's long forms only.
        compound = re.fullmatch(r"(двух|трёх|четырёх|пяти|шести|семи|восьми|девяти|десяти)(местный|дневный)", lemma)
        if not compound:
            return None
        prefix, base = compound.groups()
        candidates = parses(base, "ADJF", *head)
        if not candidates:
            return None
    candidate = candidates[0]
    pos = candidate.tag.POS
    lexeme = [p for p in candidate.lexeme if ("Supr" in p.tag) == ("Supr" in candidate.tag)]
    if pos == "PRTF":
        # A verb lexeme contains both voices and potentially both tenses.
        lexeme = [p for p in lexeme if p.tag.voice == candidate.tag.voice
                  and p.tag.tense == candidate.tag.tense]
    table = {}
    for key, gender in GENDERS.items():
        table[key] = {}
        for case, tag in CASES.items():
            # The schema has one accusative cell. Use the inanimate reading.
            tags = ("inan",) if case == "acc" and key in ("m", "pl") else ()
            value = form(lexeme, pos, *gender, tag, *tags)
            table[key][case] = prefix + value if value else None
    short = {} if prefix else by_gender(lexeme, "PRTS" if pos == "PRTF" else "ADJS")
    # OpenCorpora includes theoretical forms for some non-gradable adjectives.
    gradable = not prefix and pos == "ADJF" and "Qual" in candidate.tag and "Supr" not in candidate.tag
    return {"declension": table, "short_forms": short if any(short.values()) else None,
            **degrees(candidate.lexeme if gradable else [], stressed)}


def adverb(lemma, stressed):
    # Qualitative adverbs often coincide with the neuter short adjective.
    related = parses(lemma, "ADJS", "neut", "sing")
    if not related:
        base = {"много": "большой", "рано": "ранний", "поздно": "поздний"}.get(lemma)
        if base:
            related = parses(base, "ADJF", "masc", "nomn")
    lexeme = related[0].lexeme if related else []
    return degrees(lexeme, stressed, adverb=True)


def conjugation_type(present):
    sg2 = re.sub("ся$", "", present["sg2"] or "")
    pl3 = re.sub("ся$", "", present["pl3"] or "")
    if sg2.endswith(("ешь", "ёшь")) and pl3.endswith(("ут", "ют")):
        return "I"
    if sg2.endswith("ишь") and pl3.endswith(("ат", "ят")):
        return "II"
    return None


def verb(lemma, notes):
    candidates = parses(lemma, "INFN")
    aspect = notes.get("aspect")
    if aspect in ASPECTS:
        candidates = [p for p in candidates if ASPECTS[aspect] in p.tag]
    if not candidates:
        return None
    if not aspect:
        aspects = {p.tag.aspect for p in candidates}
        aspect = "biaspectual" if len(aspects) > 1 else ("pf" if "perf" in aspects else "impf")
    lexeme = candidates[0].lexeme
    if aspect in ASPECTS:
        lexeme = [p for p in lexeme if ASPECTS[aspect] in p.tag]
    tense = "futr" if aspect == "pf" or lemma == "быть" else "pres"
    present = {f"{k}{i}": form(lexeme, "VERB", "indc", tense, n, f"{i}per")
               for k, n in NUMBERS.items() for i in (1, 2, 3)}
    imperative = {k: form(lexeme, "VERB", "impr", "excl", n) for k, n in NUMBERS.items()}
    participles = {
        f"{voice}_{time}": form(lexeme, "PRTF", v, t, "masc", "sing", "nomn")
        for voice, v in (("active", "actv"), ("passive", "pssv"))
        for time, t in (("present", "pres"), ("past", "past"))
    }
    short = by_gender(lexeme, "PRTS", "pssv", "past")
    participles["passive_past_short"] = short if any(short.values()) else None

    # A past imperfective gerund is not a perfective gerund. Only consult an
    # opposite-aspect verb when the textbook explicitly supplies the pair.
    pair = notes.get("aspect_pair")
    gerunds = {}
    for key, tag in ASPECTS.items():
        source = lexeme
        if aspect not in (key, "biaspectual") and pair:
            partner = parses(pair.replace(units.ACUTE, ""), "INFN", tag)
            source = partner[0].lexeme if partner else []
        gerunds[key] = form(source, "GRND", tag, "pres" if key == "impf" else "past")
    return dict(aspect=aspect, aspect_pair=pair, government=[],
                conjugation_type=conjugation_type(present), present_or_future=present,
                past=by_gender(lexeme, "VERB", "indc", "past"), imperative=imperative,
                participles=participles, gerunds=gerunds)


def overlay(generated, notes):
    """Keep supplied readings, including empty arrays, false and explicit text."""
    if isinstance(notes, dict):
        result = dict(generated or {})
        for key, value in notes.items():
            result[key] = overlay(result.get(key), value)
        return result
    return notes if notes is not None else generated


def populate(word):
    for kind, item in units.audio_records(word):
        item["audio_path"] = units.audio_path(kind, item)
    pos, lemma, stressed = word["pos"], word["lemma"].lower(), word["lemma_stressed"]
    if pos not in ("noun", "adj", "adv", "verb"):
        return
    if word["morphology_verified"] and word["morphology"] and units.WORD_VALIDATOR.is_valid(word):
        return
    notes = (word["morphology"] or {}).get(pos, {})
    if pos == "noun":
        generated = noun(lemma, notes)
    elif pos == "adj":
        generated = adjective(lemma, stressed)
    elif pos == "adv":
        generated = adverb(lemma, stressed)
    else:
        generated = verb(lemma, notes)
    if generated is None:
        print(f"{word['id']}: no matching dictionary paradigm, review required", file=sys.stderr)
    else:
        word["morphology"] = {pos: overlay(generated, notes)}
    word["morphology_verified"] = False


def stress_tables(directory: Path, wanted: set[str]):
    """Stream Wiktionary-derived tables once per batch, retaining only needed keys."""
    positions, ambiguous = {}, {}
    source = directory / "ru-stress-dict.gz"
    if not source.exists():
        print(f"No {source}, leaving unknown stresses for review", file=sys.stderr)
        return positions, ambiguous
    keys = {s.encode() for s in wanted}
    with gzip.open(source) as stream:
        for line in stream:
            key, _, offset = line.partition(b"\t")
            if key in keys:
                positions[key.decode()] = int(offset)
    exceptions = directory / "ru-class-a.tsv"
    if exceptions.exists():
        for line in exceptions.read_text(encoding="utf-8").splitlines():
            if line and not line.startswith("#"):
                key, gen, nom = line.split("\t")
                ambiguous[key] = int(gen), int(nom)
    return positions, ambiguous


# Surface spelling alone cannot disambiguate these stresses. Keys include
# the grammatical slot so present and imperative forms can differ.
# https://ru.wiktionary.org/wiki/узкий
# https://ru.wiktionary.org/wiki/селить (paradigm 4c, as in the textbook се́лят)
SLOT_STRESS = {
    ("узкий", "adj", "comparative", "simple"): "у́же",
    ("селить", "verb", "present_or_future", "sg2"): "се́лишь",
    ("селить", "verb", "present_or_future", "sg3"): "се́лит",
    ("селить", "verb", "present_or_future", "pl1"): "се́лим",
    ("селить", "verb", "present_or_future", "pl2"): "се́лите",
    ("селить", "verb", "present_or_future", "pl3"): "се́лят",
    ("селить", "verb", "imperative", "sg"): "сели́",
    ("селить", "verb", "imperative", "pl"): "сели́те",
    ("селить", "verb", "gerunds", "impf"): "селя́",
}


def add_stress(words, directory):
    pending = []
    for word in words:
        if word["morphology_verified"]:
            continue
        for path, parent in units.forms(word["morphology"]):
            value = parent[path[-1]]
            if path[-1] == "aspect_pair" or not units.TOKEN.fullmatch(value):
                continue
            if units.ACUTE in value or "ё" in value.lower():
                continue
            specific = SLOT_STRESS.get((word["lemma"].lower(), *path))
            if specific and specific.replace(units.ACUTE, "") == value:
                parent[path[-1]] = specific
            elif value == word["lemma"].lower():
                parent[path[-1]] = word["lemma_stressed"]
            elif sum(c in units.VOWELS for c in value.lower()) > 1:
                pending.append((path, parent, value))
    if not directory or not pending:
        return
    positions, ambiguous = stress_tables(directory, {value for _, _, value in pending})
    for path, parent, value in pending:
        offset = positions.get(value)
        if value in ambiguous and path[0] == "noun":
            gen, nom = ambiguous[value]
            if path[1:] == ("singular", "gen"):
                offset = gen
            elif path[1] == "plural" and path[2] in ("nom", "acc"):
                offset = nom
        if offset and 0 < offset <= len(value) and value[offset - 1] in units.VOWELS:
            parent[path[-1]] = value[:offset] + units.ACUTE + value[offset:]


def enrich_units(raw, stress_dir=None):
    units.validate_units(raw, raw_notes=True)
    result = deepcopy(raw)
    words = [word for unit in result for word in unit["words"]]
    for word in words:
        populate(word)
    add_stress(words, stress_dir)
    units.validate_units(result)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    units.add_inputs(parser, "raw_dir")
    parser.add_argument("--output-dir", type=Path, default=units.PATHS["processed_dir"])
    parser.add_argument("--stress-dir", type=Path, default=STRESS_DIR,
                        help="directory with optional ru-stress-dict.gz and ru-class-a.tsv")
    args = parser.parse_args()
    try:
        result = enrich_units(units.read_inputs(args), args.stress_dir)
        for unit in result:
            target = args.output_dir / f"unit_{unit['unit_number']:02d}.json"
            with units.atomic_output(target) as temp:
                temp.write_text(json.dumps(unit, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            print(f"{target}: {len(unit['words'])} words")
    except (OSError, ValueError) as exc:
        parser.exit(1, f"{exc}\n")


if __name__ == "__main__":
    main()
