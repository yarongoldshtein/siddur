#!/usr/bin/env python3
"""Builds app/src/main/assets/siddur_mizrach.json from the Sefaria text of Siddur Edot HaMizrach.

Sources (on Sefaria, https://www.sefaria.org/Siddur_Edot_HaMizrach):
  * "Shaliehsaboo Edition" (CC0) for the three weekday services, Hallel and Mussaf.
  * "Torat Emet 357" (CC-BY-NC) for the Torah readings and the haftara blessings, shared with the other nusachim.
  * "Tanach with Nikkud" (public domain) for the Tisha B'Av morning reading and haftara.

Usage:
  python3 tools/build_mizrach.py        # downloads into tools/.cache once, then builds
"""
import unicodedata

from siddur_common import *  # noqa: F401,F403

B = "Siddur Edot HaMizrach"
V = "Shaliehsaboo Edition"

# One blessing ending writes the Name with shuruk in place of kubutz; the same text elsewhere has יֻהֻוֻהֻ.
SHURUK_NAME = "יוּהוּווּהוּ"
# Words said only on Shabbat or Yom Tov, inside the festival text.
SHABBAT_WORDS = re.compile(r'<small>\s*<small>(?:בשבת|ביו"ט מוסיף)</small>[^<]*</small>')
# An addition for the Ten Days of Repentance inside a paragraph.
AYT_INSERT = re.compile(r"<small>(?:<small>)?\s*בעשרת ימי תשובה אומר(?:ים)?:\s*(?:</small>)?\s*(.+?)</small>")
# The instruction that starts a paragraph said only on some days; the app shows its own label.
LABEL = re.compile(r"^<small>([^<]*)</small>\s*")


WIDE = re.compile("[יִ-ﭏ]")  # letters with points as one presentation-form character


def text(html):
    return WIDE.sub(lambda m: unicodedata.normalize("NFKC", m.group()), html.replace(SHURUK_NAME, "יֻהֻוֻהֻ"))


def weekday(html):
    return SHABBAT_WORDS.sub(" ", text(html))


def body(html):
    return unwrap(clean(html))


def ayt_split(html):
    """A paragraph with a Ten Days of Repentance addition, as separate paragraphs so only today's is shown."""
    m = AYT_INSERT.search(html)
    head, insert, tail = html[:m.start()].rstrip(), m.group(1).strip(), html[m.end():].strip()
    if insert == "הַשָּׁלוֹם":  # עושה שלום / עושה השלום: the whole short paragraph, in each version
        words = head.rsplit(" ", 1)[0]
        return [("p", body(f"{head} {tail}"), "!AYT"), ("p", body(f"{words} {insert} {tail}"), "AYT")]
    if insert.startswith("הַמֶּלֶךְ"):  # the blessing's ending, in place of the ordinary one
        at = head.rfind(", ") + 1
        out = [("p", body(head[:at]), None), ("p", body(head[at:]), "!AYT"), ("p", body(insert), "AYT")]
    else:
        out = [("p", body(head), None), ("p", body(insert), "AYT")]
    return out + ([("p", body(tail), None)] if plain(tail).strip() else [])


def without_labels(chunk):
    """Drops the instruction that opens a day-dependent paragraph, such as בחנוכה אומרים."""
    for it in chunk:
        if it.get("c") and it["k"] == "p":
            m = LABEL.match(it["t"])
            if m and pointed_ratio(m.group(1)) < 0.3 and plain(it["t"][m.end():]).strip():
                it["t"] = it["t"][m.end():].lstrip("\n ")
    return chunk


def em(section, lo=0, hi=None, conds=None, skip=(), override=None, transform=text, ayt=True):
    """Paragraphs lo..hi of a section; Ten Days of Repentance additions become their own paragraphs
    (with ayt=False, for Mussaf, which is never said then, they are dropped)."""
    raw = flatten(fetch(section, V, B))
    hi = len(raw) - 1 if hi is None else hi
    override = dict(override or {})
    for i in range(lo, hi + 1):
        html = transform(str(raw[i]))
        if i not in override and i not in skip and AYT_INSERT.search(html):
            override[i] = ayt_split(html) if ayt else [("p", body(AYT_INSERT.sub("", html)), None)]
    return without_labels(items(section, V, lo, hi, conds, skip, override, book=B, transform=transform))


seasons = [("p", "מוֹרִיד הַטָּל.", "MORID_TAL"), ("p", "מַשִּׁיב הָרֽוּחַ וּמוֹרִיד הַגֶּֽשֶׁם.", "MASHIV")]
DOW = {(2, 3): "DOW1", (4, 5): "DOW2", (6, 7): "DOW3", (8, 9): "DOW4", (10, 11): "DOW5", (12, 13): "DOW6"}

# ---------------------------------------------------------------- Hallel
hallel = em("Rosh Hodesh, Hallel", hi=33, skip={7, 10, 23}, conds={
    (1, 4): "HALLEL_SHALEM", 8: "HALLEL_SHALEM", 11: "HALLEL_SHALEM", 24: "HALLEL_SHALEM", (27, 29): "!CHANUKAH",
})

# ---------------------------------------------------------------- Mussaf
RCM = "Rosh Hodesh, Mussaf"
rc_mussaf = em(RCM, hi=40, skip={1}, conds={(17, 19): "CHANUKAH"}, override={5: seasons}, ayt=False)
after_mussaf = em(RCM, lo=41, hi=47)  # יהי שם and קדיש תתקבל

FM = "Prayers for Three Festivals, Mussaf"
moed_mussaf = em(FM, hi=56, transform=weekday, ayt=False, override={4: seasons},
                 skip={6, 7, 13, 15, 17, 23, 25, 29, 30},
                 conds={14: "PESACH", 16: "SUKKOT", 22: "PESACH", 24: "SUKKOT"})
FA = "Prayers for Three Festivals, Amidah"
moed_psalm = em(FA, lo=62, hi=68, conds={(62, 63): "PESACH", (64, 65): "SUKKOT"})

# ---------------------------------------------------------------- Shacharit
S = "Weekday Shacharit, "
P = "Preparatory Prayers, "
TR = S + "Torah Reading"
torah_out = em(TR, hi=17, conds={(1, 3): "TACHANUN", (4, 5): "!TACHANUN"})
torah_half_kaddish = em(TR, lo=19, hi=20)
torah_back = em(S + "Uva LeSion", lo=8, hi=9)

shacharit = [
    part("השכמת הבוקר", em(P + "Modeh Ani", transform=lambda h: modah(text(h)))),
    # Women say their blessing without the Name, as the source instructs.
    part("ברכות השחר", em(P + "Morning Blessings", skip={21, 23, 24}, override={22: [(
        "p", "<b>בָּרוּךְ</b> אַתָּה יְהוָֹה, אֱלֹהֵֽינוּ מֶֽלֶךְ הָעוֹלָם, שֶׁלֹּא עָשַׂנִי אִשָּׁה / בָּרוּךְ שֶׁעָשַׂנִי כִּרְצוֹנוֹ:", None)]})),
    part("ברכות התורה", em(P + "Torah Blessings")),
    part("פתיחת אליהו", em(S + "Petichat Eliyahu")),
    part("ציצית ותפילין", em(S + "Order of Talit"), em(S + "Order of Tefillin")),
    part("תפילת חנה ופרשת העקדה", em(S + "Hanna's Prayer"), em(S + "Morning Prayer")),
    part("פטום הקטורת", em(S + "Incense Offering")),
    part("הודו", em(S + "Hodu", hi=5), em(S + "Hodu", lo=6, hi=7, conds={(6, 7): "AYT"}),
         only_when_said(em(S + "Hodu", lo=7, hi=7, conds={7: "HOSHANA_RABBA&!AYT"})),
         em(S + "Hodu", lo=8, skip={12})),
    part("פסוקי דזמרה", em(S + "Pesukei D'Zimra", conds={2: "MIZMOR_LETODA", (19, 20): "AYT"})),
    part("קריאת שמע וברכותיה", em(S + "The Shema")),
    part("עמידה", em(S + "Amida", skip={72}, override={4: seasons}, conds={
        (14, 16): "FAST", (18, 19): "BERACHA", (20, 21): "TAL_UMATAR", (29, 30): "FAST",
        (33, 38): "YAALEH", 35: "RC", 36: "PESACH", 37: "SUKKOT",
        (45, 48): "ALHANISSIM", 47: "CHANUKAH", 48: "PURIM",
        (73, 105): "AYT&AVINU_MALKEINU", (106, 107): "!TACHANUN&!HALLEL",
    })),
    part("הלל", hallel, cond="HALLEL"),
    part("וידוי ותחנון", em(S + "Vidui", skip={10, 11}, conds={12: "!MON_THU", (13, 33): "MON_THU"}),
         cond="TACHANUN"),
    part("חצי קדיש", em(S + "Vidui", lo=12, hi=12), cond="!TACHANUN&!HALLEL"),
    part("ספר תורה", torah_out, readings, torah_half_kaddish, tisha_bav_haftara, cond="TORAH"),
    part("אשרי ובא לציון",
         em(S + "Ashrei", skip={4}, conds={5: "TACHANUN"}),
         em(S + "Uva LeSion", hi=2), em(S + "Uva LeSion", lo=3, hi=7, conds={(3, 7): "!MUSSAF"}),
         chunk_cond("TORAH&!MUSSAF", torah_back)),
    part("בית יעקב", em(S + "Beit Yaakov", skip={1}, conds={2: "TACHANUN"})),
    part("שיר של יום", em(S + "Song of the Day", skip={14, 15, 16, 17, 22, 23}, conds={
        **DOW, (18, 19): "CHANUKAH", (20, 21): "PURIM", (24, 25): "MOURNER", (27, 29): "!MUSSAF",
    })),
    part("חצי קדיש לפני מוסף", em("Rosh Hodesh, Song of the Day", lo=14), cond="MUSSAF"),
    part("מוסף לראש חודש", rc_mussaf, cond="RC&MUSSAF"),
    part("מוסף לחול המועד", moed_mussaf, cond="CHOL_HAMOED&MUSSAF"),
    part("קדיש תתקבל", after_mussaf, cond="MUSSAF"),
    part("מזמור לחול המועד", moed_psalm, cond="CHOL_HAMOED&MUSSAF"),
    part("ברכי נפשי", em("Rosh Hodesh, Barchi Nafshi"), cond="RC"),
    part("קוה ופטום הקטורת", em(S + "Kaveh")),
    part("עלינו", em(S + "Alenu")),
]

# ---------------------------------------------------------------- Mincha
M = "Weekday Mincha, "
mincha = [
    part("קרבנות ואשרי", em(M + "Offerings")),
    part("קריאת התורה", torah_out, fast_mincha, fast_haftara, torah_back, torah_half_kaddish, cond="TORAH"),
    part("עמידה", em(M + "Amida", override={4: seasons}, conds={
        (13, 15): "FAST", (17, 18): "BERACHA", (19, 20): "TAL_UMATAR",
        (26, 27): "TISHA_BAV", 28: "!TISHA_BAV", (31, 32): "FAST",
        (35, 40): "YAALEH", 37: "RC", 38: "PESACH", 39: "SUKKOT",
        (45, 48): "ALHANISSIM", 47: "CHANUKAH", 48: "PURIM", (50, 62): "FAST", 69: "FAST",
        (72, 104): "AYT&AVINU_MALKEINU", (105, 106): "!TACHANUN",
    })),
    part("וידוי", em(M + "Vidui", hi=9), cond="TACHANUN"),
    part("קדיש ולמנצח", em(M + "Vidui", lo=10, conds={16: "!DOW6", (17, 18): "DOW6", (19, 20): "FAST"})),
    part("עלינו", em(M + "Alenu")),
]

# ---------------------------------------------------------------- Arvit
E = "Weekday Arvit, "
EA = E + "Amidah"
omer_days = {(4 + 3 * (d - 1), 6 + 3 * (d - 1)): f"OMER{d}" for d in range(1, 50)}
arvit = [
    part("ברכו", em(E + "Barchu", conds={(1, 2): "RC"})),
    part("קריאת שמע וברכותיה", em(E + "The Shema")),
    part("עמידה", em(EA, hi=51, override={4: seasons}, conds={
        (8, 9): "HAVDALAH", (15, 16): "BERACHA", (17, 18): "TAL_UMATAR", (26, 27): "TISHA_BAV",
        (30, 35): "YAALEH", 32: "RC", 33: "PESACH", 34: "SUKKOT",
        (39, 42): "ALHANISSIM", 41: "CHANUKAH", 42: "PURIM",
    })),
    part("ויהי נועם", em(EA, lo=53, hi=60), cond="MOTZASH"),
    part("קדיש וברכו", em(EA, lo=61)),
    part("ספירת העומר", em("Counting of the Omer", conds=omer_days), cond="OMER"),
    part("עלינו", em(E + "Alenu")),
]

siddur = {
    "sources": [
        {"title": "סידור עדות המזרח, מהדורת Shaliehsaboo", "license": "CC0",
         "url": "https://www.sefaria.org/Siddur_Edot_HaMizrach", "parts": "שחרית, מנחה וערבית, הלל ומוסף"},
        {"title": "תורת אמת 357", "license": "CC-BY-NC",
         "url": "http://www.toratemetfreeware.com", "parts": "קריאת התורה וברכות ההפטרה"},
        {"title": "תנ\"ך מנוקד", "license": "נחלת הכלל",
         "url": "https://www.sefaria.org/texts/Tanakh", "parts": "קריאת התורה וההפטרה לתשעה באב בשחרית"},
    ],
    "services": [
        {"id": "shacharit", "title": "שחרית", "parts": shacharit},
        {"id": "mincha", "title": "מנחה", "parts": mincha},
        {"id": "arvit", "title": "ערבית", "parts": arvit},
    ],
}

write(siddur, "siddur_mizrach.json")
