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
    from .course_forms import limit_generated_forms
else:
    import validate_unit as units
    from course_forms import limit_generated_forms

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
        "GRND" in p.tag and "Fimp" in p.tag,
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
        limit_generated_forms(word, generated)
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


# Ambiguous surface forms checked against the lemma paradigms at
# https://ru.wiktionary.org/wiki/<lemma>. Never apply across parts of speech.
SLOT_STRESS.update({
    ("полный", "adj", "short_forms", "m"): "по́лон",
    ("полный", "adj", "short_forms", "n"): "полно́",
    ("толстый", "adj", "short_forms", "pl"): "то́лсты",
    ("прямой", "adj", "short_forms", "pl"): "пря́мы",
    ("готовый", "adj", "short_forms", "m"): "гото́в",
    ("добрый", "adj", "short_forms", "n"): "до́бро",
    ("добрый", "adj", "short_forms", "pl"): "до́бры",
    ("бодрый", "adj", "short_forms", "pl"): "бо́дры",
    ("глухой", "adj", "short_forms", "pl"): "глу́хи",
    ("жидкий", "adj", "short_forms", "m"): "жи́док",
    ("жидкий", "adj", "short_forms", "pl"): "жи́дки",
    ("забрать", "verb", "past", "f"): "забрала́",
    ("богатый", "adj", "comparative", "simple"): "бога́че",
    ("сытный", "adj", "comparative", "simple"): "сытне́е",
    ("принять", "verb", "present_or_future", "sg1"): "приму́",
    ("принять", "verb", "present_or_future", "sg3"): "при́мет",
    ("принять", "verb", "present_or_future", "pl2"): "при́мете",
    ("постричь", "verb", "past", "m"): "постри́г",
    ("пойти", "verb", "past", "n"): "пошло́",
    ("терпеть", "verb", "present_or_future", "pl1"): "те́рпим",
    ("изменить", "verb", "present_or_future", "pl2"): "изме́ните",
    ("солить", "verb", "present_or_future", "pl1"): "со́лим",
    ("солить", "verb", "present_or_future", "pl2"): "со́лите",
})
for _lemma, _form in {
    "спасти": "спасу́", "махать": "машу́", "пустить": "пущу́",
    "солить": "солю́", "сушить": "сушу́",
}.items():
    SLOT_STRESS[_lemma, "verb", "present_or_future", "sg1"] = _form
for _lemma, _form in {
    "постричь": "постриги́", "махать": "маши́", "заселить": "засели́",
    "делить": "дели́", "варить": "вари́", "солить": "соли́", "сушить": "суши́",
}.items():
    SLOT_STRESS[_lemma, "verb", "imperative", "sg"] = _form

# Stress depends on the noun's meaning and case, not the surface spelling.
# Compare бело́к (protein) with бе́лка (squirrel), бе́регу with на берегу́.
NOUN_READINGS = {
    "проводы": {"plural.gen": "про́водов", "plural.dat": "про́водам",
                "plural.ins": "про́водами", "plural.pre": "про́водах"},
    "статья": {"singular.acc": "статью́"},
    "тур": {"singular.pre": "ту́ре", "plural.nom": "ту́ры", "plural.acc": "ту́ры"},
    "бег": {"singular.dat": "бе́гу"},
    "берег": {"singular.dat": "бе́регу"},
    "золото": {"singular.ins": "зо́лотом"},
    "роль": {"plural.gen": "роле́й", "plural.dat": "роля́м",
             "plural.ins": "роля́ми", "plural.pre": "роля́х"},
    "гвоздика": {"plural.gen": "гвозди́к"},
    "яйцо": {"singular.pre": "яйце́"},
    "пирог": {"singular.pre": "пироге́", "plural.nom": "пироги́", "plural.acc": "пироги́"},
    "белок": {"singular.gen": "белка́", "singular.dat": "белку́", "singular.pre": "белке́",
              "plural.nom": "белки́", "plural.acc": "белки́", "plural.dat": "белка́м",
              "plural.ins": "белка́ми", "plural.pre": "белка́х"},
}
for _lemma, _readings in NOUN_READINGS.items():
    for _slot, _form in _readings.items():
        SLOT_STRESS[_lemma, "noun", *_slot.split(".")] = _form


# Restrict regular -ее to course adjectives with invariant stem stress.
# See «Словарь ударений русского языка», приложение II, comparative section.
STEM_COMPARATIVES = frozenset("""
волнистый молчаливый высокомерный уникальный застенчивый лицемерный скрытный
небрежный замкнутый требовательный равнодушный популярный стандартный
виноватый банальный бесконечный мобильный познавательный пушистый профессиональный
""".split())


# Fixed-stress stems. Preserve the book's marking of both components.
FIXED_NOUN_STEMS = {
    "рок-группа": "рок-гру́пп", "пинг-понг": "пинг-по́нг",
    "конференц-зал": "конфере́нц-за́л", "ток-шоу": "ток-шо́у",
    "кока-кола": "ко́ка-ко́л", "скайп": "Ска́йп", "фонтанка": "фонта́нк",
}


def stem_reading(word, path, value):
    lemma = word["lemma"].lower()
    if path[:2] == ("adj", "declension") and lemma.endswith(("ый", "ий")):
        # Full stem-stressed adjectives keep the stress across cases.
        # Short forms and degrees have independent accent patterns.
        stem = word["lemma_stressed"][:-2].lower()
    elif path == ("adj", "comparative", "simple") and lemma in STEM_COMPARATIVES:
        stem = word["lemma_stressed"][:-2].lower()
        if value != lemma[:-2] + "ее":
            return None
    elif path[0] == "noun" and lemma in FIXED_NOUN_STEMS:
        stem = FIXED_NOUN_STEMS[lemma]
    else:
        return None
    plain = stem.replace(units.ACUTE, "")
    if value.lower().startswith(plain.lower()) and (units.ACUTE in stem or "ё" in stem):
        return stem + value[len(plain):]
    return None


def stress_plural_imperative(table):
    """Use the singular command's stress, not that of the indicative plural."""
    sg, pl = table.get("sg"), table.get("pl")
    if not sg or not pl or units.stress_error(sg):
        return
    candidate = sg + "те"
    if sg.endswith(("сь", "ся")) and pl.endswith("тесь"):
        candidate = sg[:-2] + "тесь"
    if units.ACUTE not in candidate and "ё" not in candidate:
        if sum(c in units.VOWELS for c in sg) != 1:
            return
        candidate = re.sub(f"([{units.VOWELS}])", r"\1" + units.ACUTE, candidate, count=1)
    if candidate.replace(units.ACUTE, "") == pl.replace(units.ACUTE, ""):
        table["pl"] = candidate


def add_stress(words, directory):
    pending = []
    commands = []
    for word in words:
        if word["morphology_verified"]:
            continue
        imperative = ((word["morphology"] or {}).get("verb") or {}).get("imperative")
        if imperative and imperative.get("pl") and units.ACUTE not in imperative["pl"]:
            commands.append(imperative)
        for path, parent in units.forms(word["morphology"]):
            value = parent[path[-1]]
            if path[-1] == "aspect_pair":
                continue
            if units.ACUTE in value or "ё" in value.lower():
                continue
            stem = stem_reading(word, path, value)
            if stem and not units.stress_error(stem):
                parent[path[-1]] = stem
                continue
            if not units.TOKEN.fullmatch(value):
                continue
            specific = SLOT_STRESS.get((word["lemma"].lower(), *path))
            if specific and specific.replace(units.ACUTE, "") == value:
                parent[path[-1]] = specific
            elif value == word["lemma"].lower():
                parent[path[-1]] = word["lemma_stressed"]
            elif sum(c in units.VOWELS for c in value.lower()) > 1:
                pending.append((path, parent, value))
    positions, ambiguous = {}, {}
    if directory and pending:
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
    for table in commands:
        stress_plural_imperative(table)
    # pymorphy3 lowercases proper names. Restore case after dictionary lookup.
    for word in words:
        if word["morphology_verified"] or not word["lemma"].istitle():
            continue
        for path, parent in units.forms(word["morphology"]):
            if path[0] == "noun":
                value = parent[path[-1]]
                parent[path[-1]] = value[:1].upper() + value[1:]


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
