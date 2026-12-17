"""Our own sheva-na marks (U+0592 after the sheva), from grammar rules, for paragraphs in the style that marks them."""
import re

SHEVA, MARK, DAGESH, METEG = "ְ", "֒", "ּ", "ֽ"
LONG = set("ֵָֹ")                       # qamatz, tsere, holam
LETTER = re.compile(r"[א-ת]")


def letters(word):
    """[(letter, marks)] for one word."""
    out = []
    for ch in word:
        if LETTER.match(ch):
            out.append([ch, ""])
        elif out:
            out[-1][1] += ch
    return out


FINAL = str.maketrans("ךםןףץ", "כמנפצ")
VOWELS = "ְֱֲֳִֵֶַָֹֻ"
# Qamatz before a sheva is usually qamatz gadol (the sheva then is na), except in these qamatz-katan stems.
KATAN = ("חכמ", "קדש", "אזנ", "עזנ", "תכנ", "אכל", "גדל", "ארכ", "שרש", "צהר", "חפש", "עשר")


def long_vowel(prev, word_plain, k):
    """After holam a sheva is na (the other long-vowel cases are left unmarked: too often wrong)."""
    return "ֹ" in prev[1]


def mark_word(word, rules=("dagesh", "long", "same")):
    ls = letters(word)
    if len(ls) < 3:
        return word
    plain = "".join(l for l, _ in ls).translate(FINAL)
    for k in range(1, len(ls) - 1):              # never the first or the last letter
        l, m = ls[k]
        if SHEVA not in m or MARK in m:
            continue
        rest = [x for x, _ in ls[k + 1:]]
        if len(rest) == 1 and rest[0] in "אה" and not any(v in ls[k + 1][1] for v in VOWELS):
            continue                             # before a silent final aleph/he (חֵטְא)
        p = ls[k - 1]
        hit = False
        if "double" in rules and SHEVA in p[1] and k >= 2 and SHEVA not in ls[k - 2][1]:
            hit = True                           # the second of two shevas
        elif "dagesh" in rules and DAGESH in m and any(v in p[1] for v in "ִֵֶַָֹֻ") \
                and not (l == "ו"):
            hit = True                           # a doubled letter (dagesh chazak)
        elif "long" in rules and SHEVA not in p[1] and long_vowel(p, plain, k):
            hit = True                           # after a long vowel
        elif "same" in rules and k + 1 < len(ls) and ls[k + 1][0].translate(FINAL) == l.translate(FINAL):
            hit = True                           # before the same letter
        elif "prefix" in rules and k == 1 and p[0] in "בכל" and "ִ" in p[1]:
            hit = True                           # בִּדְ: a prefix whose sheva turned to hiriq
        if hit:
            ls[k][1] = m.replace(SHEVA, SHEVA + MARK, 1)
    return "".join(l + m for l, m in ls)
