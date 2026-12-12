"""Sense-specific limits for generated forms, applied before textbook notes.

These are course readings, not claims about every figurative use of a lemma.
The reference for degrees is gramota.ru, «Степени сравнения прилагательных».
"""

# Relative adjectives (material, purpose, kinship, etc.) and attributive
# readings for which the analyzer produces inappropriate short forms.
ATTRIBUTIVE = {
    1: "двоюродный",
    2: "журнальный",
    3: "горный",
    4: "междугородный берёзовый пригородный федеральный архитектурный производственный",
    5: "карточный диссертационный электронный",
    6: "миграционный семейный коридорный блочный туалетный противопожарный",
    7: "образовательный",
    8: "бумажный сотовый информационный печатный рекламный всемирный",
    9: "лунный рисовый лодочный государственный семейный",
    10: "десертный кулинарный столичный",
    11: "предстоящий экскурсионный мемориальный",
    12: "военный отечественный вишнёвый приёмный",
}
NO_DEGREES = {
    1: "достаточно",
    2: "лично совершенно",
    4: "ежегодно",
    5: "приблизительно бесплатно удалённо дистанционно максимально",
    6: "съёмный",
    7: "одновременно ежедневно",
    10: "исконно",
    11: "бесплатный",
    12: "абсолютно",
}


def limit_generated_forms(word, table):
    unit, lemma, pos = word.get("unit"), word["lemma"].lower(), word["pos"]
    if pos in {"adj", "adv"}:
        relative = pos == "adj" and lemma in ATTRIBUTIVE.get(unit, "").split()
        # Rare short colour forms are unsuitable as beginner quiz answers.
        if relative or (pos == "adj" and unit == 1 and lemma in {"карий", "каштановый", "голубой"}):
            table["short_forms"] = None
        if relative or lemma in NO_DEGREES.get(unit, "").split():
            for degree in ("comparative", "superlative"):
                table[degree] = {"simple": None, "compound": None}
    if pos == "noun" and (unit, lemma) in {(10, "сало"), (10, "зелень")}:
        # These lessons use the food mass noun, not a countable reading.
        table["plural"] = None
    if pos == "verb":
        if unit == 9 and lemma == "воскликнуть":
            # In the textbook this is an intransitive exclamation.
            table["participles"]["passive_past"] = None
            table["participles"]["passive_past_short"] = None
        if unit == 11 and lemma == "состояться":
            # An event takes place. Do not ask the learner to command it.
            table["imperative"] = {"sg": None, "pl": None}
