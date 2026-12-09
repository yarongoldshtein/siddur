#!/usr/bin/env python3
"""Builds app/src/main/assets/siddur_ashkenaz.json from the Sefaria texts of Siddur Ashkenaz.

Sources (on Sefaria, https://www.sefaria.org/Siddur_Ashkenaz):
  * "The Metsudah siddur, 1981" (CC-BY) for the three weekday services.
  * "Daat Siddur Ashkenaz" (public domain) for Mussaf of Rosh Chodesh and Chol HaMoed and the Hoshanot.
  * "Torat Emet 357" (CC-BY-NC) for Hallel (from Siddur Sefard: the same text, with לקרוא את ההלל)
    and the Torah readings, shared with the other nusachim.
  * "Tanach with Nikkud" (public domain) for the Tisha B'Av morning reading and haftara.

Usage:
  python3 tools/build_ashkenaz.py        # downloads into tools/.cache once, then builds
"""
import unicodedata

from siddur_common import *  # noqa: F401,F403

A = "Siddur Ashkenaz"
DAAT = "Daat Siddur Ashkenaz"
S = "Weekday, Shacharit, "
M = "Weekday, Minchah, "
E = "Weekday, Maariv, "


def ash(section, **kw):
    return items(section, book=A, **kw)


# Daat prints some letters in their wide presentation forms (ﬣ for ה), and Shabbat and festival
# words inside the weekday text as <em><small>; the weekday app needs neither.
WIDE = re.compile("[יִ-ﭏ]")
SHABBAT_WORDS = re.compile(r"<em>\s*<small>[^<]*</small>\s*</em>\s*")


def daat_text(html):
    return WIDE.sub(lambda m: unicodedata.normalize("NFKC", m.group()), html)


def daat_weekday(html):
    return re.sub(r"^\s*(לפסח|סוכות) - ", "", SHABBAT_WORDS.sub("", daat_text(html)))


def daat(section, **kw):
    kw.setdefault("transform", daat_text)
    return items("Festivals, " + section, DAAT, book=A, **kw)


def yaaleh(section, cond="YAALEH"):
    """יעלה ויבוא with the day's words as separate paragraphs, so only today's is shown."""
    t = clean(flatten(fetch(section, METSUDAH, A))[2])
    at = t.index('<small>לר"ח')
    head, pos, words = t[:at].strip(), at, []
    for _ in range(3):  # לר"ח: ... לפסח: ... לסכות: ...
        m = re.compile(r"\s*<small>[^<]*</small>\s*([^<:]*):").match(t, pos)
        words.append(m.group(1).strip())
        pos = m.end()
    return [("p", head, cond),
            ("p", words[0] + ":", "RC"), ("p", words[1] + ":", "PESACH"), ("p", words[2] + ":", "SUKKOT"),
            ("p", t[pos:].strip(), cond)]


def kaddish_shalem(cond_end=None, lo=0):
    """The full Kaddish; with cond_end, the lines after the half Kaddish only when it holds."""
    return ash(S + "Concluding Prayers, Kaddish Shalem", lo=lo, conds={(5, 7): cond_end} if cond_end else None)


# ---------------------------------------------------------------- Amidah
def amidah(service, sections):
    """The blessings of the Amidah, each section with its own conditions by index."""
    out = []
    for name, conds, override in sections:
        out += ash(f"Weekday, {service}, {name}", conds=conds, override=override)
    return out


# ---------------------------------------------------------------- Hallel (Torat Emet, from Siddur Sefard)
hallel = items("Rosh Chodesh, Hallel", TORAT_EMET, lo=1, hi=24, conds={(5, 6): "HALLEL_SHALEM", (8, 9): "HALLEL_SHALEM"})

# ---------------------------------------------------------------- Hoshanot (Daat)
H = "Sukkot, Hosha'anot, "
# HOSH1..HOSH6 as in DayRules: למען אמתך, אבן שתיה, אום אני חומה, אדון המושיע, אערוך שועי, אל למושעות.
# Daat's rules for Ashkenaz ("כשחל ביום...") give the same Hoshana on each day as that table.
def joined(chunk):
    """Short lines of one piyut as one paragraph."""
    return [item("p", " ".join(it["t"] for it in chunk), chunk[0].get("c"))]


hoshanot = (daat(H + "First Day of Sukkot", hi=1)
            + only_when_said(daat(H + "First Day of Sukkot", lo=3, hi=3, conds={3: "HOSH1"}))
            + only_when_said(daat(H + "Second Day of Sukkot", lo=9, hi=9, conds={9: "HOSH2"}))
            + only_when_said(daat(H + "Fourth Day of Sukkot", lo=13, hi=13, conds={13: "HOSH3"}))
            + only_when_said(joined(daat(H + "Sixth Day of Sukkot", lo=3, hi=24, conds={(3, 24): "HOSH4"})))
            + only_when_said(daat(H + "Third Day of Sukkot", lo=3, hi=3, conds={3: "HOSH5"}))
            + only_when_said(joined(daat(H + "Fifth Day of Sukkot", lo=3, hi=24, conds={(3, 24): "HOSH6"})))
            + daat(H + "Third Day of Sukkot", lo=6, hi=22))
hoshana_rabba = (daat(H + "Hosha'ana Rabba", hi=14) + joined(daat(H + "Hosha'ana Rabba", lo=15, hi=36))
                 + daat(H + "Hosha'ana Rabba", lo=37) + daat(H + "Third Day of Sukkot", lo=22, hi=22))

# ---------------------------------------------------------------- Mussaf (Daat)
seasons = [("p", "מוֹרִיד הַטָּל:", "MORID_TAL"), ("p", "מַשִּׁיב הָרוּחַ וּמוֹרִיד הַגֶּשֶׁם:", "MASHIV")]
RCM = "Rosh Chodesh, Musaf Amidah for Rosh Chodesh, "
rc_mussaf = (daat(RCM + "Avot")
             + daat(RCM + "Gevurot", override={1: seasons, 2: []})
             + daat(RCM + "Kedushah, Kedushat HaShem", override={
                 9: [("p", "בָּרוּךְ אַתָּה ה' הָאֵל הַקָּדושׁ:", None)],
                 10: [("i", "ביחיד:", None)],
             })
             + daat(RCM + "Sanctity of the Day", transform=daat_weekday)
             + daat(RCM + "Avodah")
             + daat(RCM + "Hodayah", conds={(7, 13): "CHANUKAH"})
             + daat(RCM + "Birkat Kohanim")
             + daat(RCM + "Peace")
             + daat(RCM + "Passages Ending Amidah"))

SRM = "Shalosh Regalim, Mussaf, "
sacrifices = {42: 2, 45: 3, 48: 4, 51: 5, 54: 6, 57: 7}
moed_mussaf = (daat(SRM + "Avot")
               + daat(SRM + "Gevurot", override={1: [], 2: seasons})
               + daat(SRM + "Kedusha", skip={18}, conds={(0, 9): "HOSHANA_RABBA", (11, 17): "!HOSHANA_RABBA"})
               + [item("i", "ביחיד:", None)] + daat(SRM + "Sanctity of the Name")
               + daat(SRM + "Sanctity of the Day", hi=17, transform=daat_weekday,
                      skip={2, 4, 6, 8, 14, 16}, conds={3: "PESACH", 5: "SUKKOT", 13: "PESACH", 15: "SUKKOT"})
               + daat(SRM + "Sanctity of the Day", lo=37, hi=38, conds={(37, 38): "PESACH"})
               + only_when_said([it for d, n in sacrifices.items()
                                 for it in daat(SRM + "Sanctity of the Day", lo=d, hi=d, conds={d: f"SKORBAN{n}"})])
               + daat(SRM + "Sanctity of the Day", lo=35, hi=35, transform=daat_weekday)
               + daat(SRM + "Sanctity of the Day", lo=66, hi=68, transform=daat_weekday)
               + daat(SRM + "Avodah")
               + daat(SRM + "Modim")
               + daat(SRM + "Birkat Kohanim")
               + daat(SRM + "Peace")
               + daat(SRM + "Concluding Prayer"))

# ---------------------------------------------------------------- Shacharit
P = S + "Preparatory Prayers, "
K = P + "Korbanot, "
D = S + "Pesukei Dezimra, "
B = S + "Blessings of the Shema, "
T = S + "Torah Reading, "
C = S + "Concluding Prayers, "

shacharit_amidah = amidah("Shacharit", [
    ("Amidah, Patriarchs", {(3, 4): "AYT"}, None),
    ("Amidah, Divine Might", {(1, 2): "MORID_TAL", (3, 5): "MASHIV", (7, 8): "AYT"}, None),
    ("Amidah, Holiness of God", {1: "!AYT", (2, 3): "AYT"}, None),
    ("Amidah, Kedushah", None, None),
    ("Amidah, Knowledge", None, None),
    ("Amidah, Repentance", None, None),
    ("Amidah, Forgiveness", None, None),
    ("Amidah, Redemption", {1: "FAST"}, None),
    ("Amidah, Healing", None, None),
    ("Amidah, Prosperity", {(1, 2): "BERACHA", (3, 4): "TAL_UMATAR", 6: "TAL_UMATAR"}, None),
    ("Amidah, Gathering the Exiles", None, None),
    ("Amidah, Justice", {1: "!AYT", (2, 3): "AYT"}, None),
    ("Amidah, Against Enemies", None, None),
    ("Amidah, The Righteous", None, None),
    ("Amidah, Rebuilding Jerusalem", None, None),
    ("Amidah, Kingdom of David", None, None),
    ("Amidah, Response to Prayer", None, None),
    ("Amidah, Temple Service", {(1, 3): "YAALEH"}, {2: yaaleh(S + "Amidah, Temple Service")}),
    ("Amidah, Thanksgiving", {(4, 5): "ALHANISSIM", 6: "CHANUKAH", 7: "PURIM", (9, 10): "AYT"}, None),
    ("Amidah, Birkat Kohanim", None, None),
    ("Amidah, Peace", {(1, 2): "AYT"}, None),
    ("Amidah, Concluding Passage", None, None),
])

shacharit = [
    part("השכמת הבוקר", ash(P + "Modeh Ani", skip={1}, transform=modah), ash(P + "Netilat Yadayim"), ash(P + "Asher Yatzar"),
         ash(P + "Elokai Neshama")),
    part("ציצית וברכות התורה", ash(P + "Tzitzit"), ash(P + "Torah Blessings"), ash(P + "Torah Study")),
    part("טלית ותפילין", ash(P + "Tallit"), ash(P + "Tefillin")),
    part("מה טובו, אדון עולם ויגדל", ash(P + "Ma Tovu"), ash(P + "Adon Olam"), ash(P + "Yigdal")),
    part("ברכות השחר", ash(P + "Morning Blessings", skip={4}, override={3: [(
        "p", "<b>בָּרוּךְ</b> אַתָּה יְהֹוָה אֱלֹהֵֽינוּ מֶֽלֶךְ הָעוֹלָם שֶׁלֹּא עָשַֽׂנִי אִשָּׁה / שֶׁעָשַֽׂנִי כִּרְצוֹנוֹ:", None)]})),
    part("פרשת העקדה", ash(P + "Akedah"), ash(P + "Sovereignty of Heaven")),
    part("קרבנות",
         ash(K + "Kiyor"), ash(K + "Terumat HaDeshen"), ash(K + "Korban HaTamid"), ash(K + "Ketoret"),
         ash(K + "Order of the Temple Service", conds={(3, 4): "RC"}),
         ash(K + "Laws of Sacrifices"), ash(K + "Baraita of Rabbi Yishmael"), ash(K + "Kaddish DeRabbanan")),
    part("פסוקי דזמרה",
         ash(D + "Introductory Psalm"), ash(D + "Mourner's Kaddish"), ash(D + "Barukh She'amar"), ash(D + "Hodu"),
         ash(D + "Mizmor Letoda", conds={(0, 1): "MIZMOR_LETODA"}), ash(D + "Yehi Chevod"), ash(D + "Ashrei"),
         ash(D + "Psalm 146"), ash(D + "Psalm 147"), ash(D + "Psalm 148"), ash(D + "Psalm 149"), ash(D + "Psalm 150"),
         ash(D + "Closing Verses"), ash(D + "Vayevarech David"), ash(D + "Ata Hu"), ash(D + "Az Yashir"),
         ash(D + "Yishtabach"), ash(D + "Psalm 130", conds={(0, 1): "AYT"}), ash(D + "Half Kaddish")),
    part("קריאת שמע וברכותיה",
         ash(B + "Barchu"), ash(B + "First Blessing before Shema"), ash(B + "Second Blessing before Shema"),
         ash(B + "Shema"), ash(B + "Blessing after Shema")),
    part("עמידה", shacharit_amidah),
    part("הלל", hallel, cond="HALLEL"),
    part("קדיש אחרי הלל", kaddish_shalem("!CHANUKAH"), cond="HALLEL"),
    part("וידוי ושלוש עשרה מידות", ash(S + "Post Amidah, Vidui and 13 Middot"), cond="TACHANUN"),
    part("אבינו מלכנו", ash(S + "Post Amidah, Avinu Malkenu", hi=52, conds={
        4: "AYT", 5: "FAST", (20, 25): "AYT", (26, 31): "FAST",
    }), cond="AVINU_MALKEINU"),
    part("תחנון",
         ash(S + "Post Amidah, Tachanun, For Monday and Thursday", conds={(0, 7): "MON_THU"}),
         ash(S + "Post Amidah, Tachanun, Nefilat Apayim"),
         ash(S + "Post Amidah, Tachanun, God of Israel", conds={(0, 10): "MON_THU"}),
         ash(S + "Post Amidah, Tachanun, Shomer Yisrael"), cond="TACHANUN"),
    part("חצי קדיש", ash(S + "Post Amidah, Tachanun, Half Kaddish", hi=5), cond="!HALLEL"),
    part("קריאת התורה",
         ash(T + "Removing the Torah from Ark, El Erech Appayim", conds={(0, 1): "MON_THU&TACHANUN"}),
         ash(T + "Removing the Torah from Ark, Vayehi Binsoa"),
         ash(T + "Removing the Torah from Ark, Berich Shmei"),
         ash(T + "Removing the Torah from Ark, Lekha Hashem"),
         ash(T + "Removing the Torah from Ark, Av Harachamim"),
         ash(T + "Removing the Torah from Ark, Vetigaleh Veteraeh"),
         ash(T + "Reading from Sefer, Birkat HaTorah"),
         readings,
         ash(T + "Reading from Sefer, Birkat Hagomel"),
         ash(T + "Reading from Sefer, Half Kaddish"),
         ash(T + "Reading from Sefer, Raising the Torah", hi=2),
         tisha_bav_haftara,
         ash(T + "Reading from Sefer, Raising the Torah", lo=3, conds={(3, 8): "MON_THU&TACHANUN"}),
         ash(T + "Returning Sefer to Aron, Yehalelu"),
         ash(T + "Returning Sefer to Aron, LeDavid Mizmor"),
         ash(T + "Returning Sefer to Aron, Uvenucho Yomar"), cond="TORAH"),
    part("אשרי ובא לציון",
         ash(C + "Ashrei"), ash(C + "Lamenatze'ach", conds={(0, 1): "LAMNATZEACH"}), ash(C + "Uva Letzion")),
    part("קדיש", kaddish_shalem("!MUSSAF")),
    part("מוסף לראש חודש", rc_mussaf, cond="RC&MUSSAF"),
    part("מוסף לחול המועד", moed_mussaf, cond="CHOL_HAMOED&MUSSAF"),
    part("הושענות", chunk_cond("!HOSHANA_RABBA", hoshanot, quiet=True),
         chunk_cond("HOSHANA_RABBA", hoshana_rabba, quiet=True), cond="HOSHANOT"),
    part("קדיש שלם", kaddish_shalem(), cond="MUSSAF"),
    part("עלינו", ash(C + "Alenu"), ash(C + "Mourner's Kaddish")),
    part("שיר של יום",
         ash(C + "Song of the Day", conds={
             (1, 3): "DOW1", (4, 6): "DOW2", (7, 9): "DOW3", (10, 12): "DOW4", (13, 15): "DOW5", (16, 18): "DOW6",
         }),
         ash(C + "Mourner's Kaddish"),
         chunk_cond("RC", ash(C + "Barchi Nafshi")), chunk_cond("RC", ash(C + "Mourner's Kaddish"))),
    part("לדוד ה' אורי וקדיש", ash(C + "LeDavid", conds={(0, 8): "ELUL"})),
    part("אין כאלוקינו ופיטום הקטורת",
         ash(C + "Korbanot (Israel), Ein Kelohenu"), ash(C + "Korbanot (Israel), Pitum HaKetoret"),
         ash(C + "Korbanot (Israel), Mourner's Kaddish"), ash(C + "Korbanot (Israel), Barchu"), cond="!DIASPORA"),
]

# ---------------------------------------------------------------- Mincha
MA = "Amida, "
mincha = [
    part("אשרי וחצי קדיש", ash(M + "Ashrei")),
    part("קריאת התורה",
         ash(T + "Removing the Torah from Ark, Vayehi Binsoa"),
         ash(T + "Removing the Torah from Ark, Berich Shmei"),
         ash(T + "Removing the Torah from Ark, Lekha Hashem"),
         ash(T + "Removing the Torah from Ark, Av Harachamim"),
         ash(T + "Removing the Torah from Ark, Vetigaleh Veteraeh"),
         ash(T + "Reading from Sefer, Birkat HaTorah"),
         fast_mincha,
         ash(T + "Reading from Sefer, Raising the Torah", hi=2),
         fast_haftara,
         ash(T + "Returning Sefer to Aron, Yehalelu"),
         ash(T + "Returning Sefer to Aron, LeDavid Mizmor"),
         ash(T + "Returning Sefer to Aron, Uvenucho Yomar"),
         ash(T + "Reading from Sefer, Half Kaddish"), cond="TORAH"),
    part("עמידה", amidah("Minchah", [
        (MA + "Patriarchs", {(4, 5): "AYT"}, None),
        (MA + "Divine Might", {(1, 2): "MORID_TAL", (3, 5): "MASHIV", (7, 8): "AYT"}, None),
        (MA + "Holiness of God", {1: "!AYT", (2, 3): "AYT"}, None),
        (MA + "Keduasha", None, None),
        (MA + "Knowledge", None, None),
        (MA + "Repentance", None, None),
        (MA + "Forgiveness", None, None),
        (MA + "Redemption", {1: "FAST"}, None),
        (MA + "Healing", None, None),
        (MA + "Prosperity", {(1, 2): "BERACHA", (3, 4): "TAL_UMATAR", 6: "TAL_UMATAR"}, None),
        (MA + "Gathering the Exiles", None, None),
        (MA + "Justice", {1: "!AYT", (2, 3): "AYT"}, None),
        (MA + "Against Enemies", None, None),
        (MA + "The Righteous", None, None),
        (MA + "Rebuilding Jerusalem", {0: "!TISHA_BAV", (1, 2): "TISHA_BAV", 3: "!TISHA_BAV"}, None),
        (MA + "Kingdom of David", None, None),
        (MA + "Response to Prayer", {(1, 2): "FAST"}, None),
        (MA + "Temple Service", {(1, 3): "YAALEH"}, {2: yaaleh(M + "Amida, Temple Service")}),
        (MA + "Thanksgiving", {(4, 5): "ALHANISSIM", 6: "CHANUKAH", 7: "PURIM", (9, 10): "AYT"}, None),
        (MA + "Birkat Kohanim", {(0, 2): "FAST"}, None),
        (MA + "Peace", {0: "!FAST", 1: "FAST", (2, 3): "AYT"}, None),
        (MA + "Concluding Passage", None, None),
    ])),
    part("אבינו מלכנו", ash(M + "Post Amidah, Avinu Malkenu", conds={
        4: "AYT", 5: "FAST", (20, 25): "AYT", (26, 31): "FAST",
    }), cond="AVINU_MALKEINU"),
    part("תחנון", ash(M + "Post Amidah, Tachanun, Nefilat Appayim"), ash(M + "Post Amidah, Tachanun, Shomer Yisrael"),
         cond="TACHANUN"),
    part("קדיש שלם", ash(M + "Post Amidah, Kaddish Shalem")),
    part("עלינו", ash(M + "Concluding Prayers, Alenu"), ash(M + "Concluding Prayers, Mourner's Kaddish")),
]

# ---------------------------------------------------------------- Arvit
EA = "Amidah, "
omer_days = {(5 + d - 1): f"OMER{d}" for d in range(1, 50)}

arvit = [
    part("והוא רחום וברכו", ash(E + "Vehu Rachum"), ash(E + "Barchu")),
    part("קריאת שמע וברכותיה",
         ash(E + "Blessings of the Shema, First Blessing before Shema"),
         ash(E + "Blessings of the Shema, Second Blessing before Shema"),
         ash(E + "Blessings of the Shema, Shema"),
         ash(E + "Blessings of the Shema, First Blessing after Shema"),
         ash(E + "Blessings of the Shema, Second Blessing after Shema"),
         ash(E + "Blessings of the Shema, Third Blessing after Shema", conds={(0, 2): "DIASPORA"}),
         ash(E + "Blessings of the Shema, Half Kaddish")),
    part("עמידה", amidah("Maariv", [
        (EA + "Patriarchs", {(3, 4): "AYT"}, None),
        (EA + "Divine Might", {(1, 2): "MORID_TAL", (3, 5): "MASHIV", (7, 8): "AYT"}, None),
        (EA + "Holiness of God", {2: "!AYT", (3, 4): "AYT"}, None),
        (EA + "Knowledge", {1: "HAVDALAH"}, None),
        (EA + "Repentance", None, None),
        (EA + "Forgiveness", None, None),
        (EA + "Redemption", None, None),
        (EA + "Healing", None, None),
        (EA + "Prosperity", {1: "BERACHA", 2: "TAL_UMATAR", 4: "TAL_UMATAR"}, None),
        (EA + "Gathering the Exiles", None, None),
        (EA + "Justice", {1: "!AYT", (2, 3): "AYT"}, None),
        (EA + "Against Enemies", None, None),
        (EA + "The Righteous", None, None),
        (EA + "Rebuilding Jerusalem", None, None),
        (EA + "Kingdom of David", None, None),
        (EA + "Response to Prayer", None, None),
        (EA + "Temple Service", {(1, 2): "YAALEH"}, {2: yaaleh(E + "Amidah, Temple Service")}),
        (EA + "Thanksgiving", {(2, 3): "ALHANISSIM", 4: "CHANUKAH", 5: "PURIM", (7, 8): "AYT"}, None),
        (EA + "Peace", {(1, 2): "AYT"}, None),
        (EA + "Concluding Passage", None, None),
    ])),
    part("קדיש", ash(E + "Kaddish Shalem", conds={(6, 8): "!MOTZASH"})),
    part("ויהי נועם", ash(E + "Additions for Motza'ei Shabbat, Viyehi Noam"),
         ash(S + "Concluding Prayers, Kaddish Shalem"), cond="MOTZASH"),
    part("ספירת העומר", ash(E + "Sefirat HaOmer", conds=omer_days), cond="OMER"),
    part("עלינו", ash(E + "Alenu"), ash(E + "Mourner's Kaddish")),
    part("לדוד ה' אורי וקדיש", ash(E + "LeDavid", conds={(0, 8): "ELUL"})),
]

siddur = {
    "sources": [
        {"title": "סידור מצודה (נוסח אשכנז), 1981", "license": "CC-BY",
         "url": "https://www.sefaria.org/Siddur_Ashkenaz", "parts": "שחרית, מנחה וערבית"},
        {"title": "סידור אשכנז של דעת", "license": "נחלת הכלל",
         "url": "https://www.sefaria.org/Siddur_Ashkenaz", "parts": "מוסף לראש חודש ולחול המועד, והושענות"},
        {"title": "תורת אמת 357", "license": "CC-BY-NC",
         "url": "http://www.toratemetfreeware.com", "parts": "הלל וקריאת התורה"},
        {"title": "תנ\"ך מנוקד", "license": "נחלת הכלל",
         "url": "https://www.sefaria.org/texts/Tanakh", "parts": "קריאת התורה וההפטרה לתשעה באב בשחרית"},
    ],
    "services": [
        {"id": "shacharit", "title": "שחרית", "parts": shacharit},
        {"id": "mincha", "title": "מנחה", "parts": mincha},
        {"id": "arvit", "title": "ערבית", "parts": arvit},
    ],
}

# In the weekday Amidah the individual's אתה קדוש comes after the Kedusha of the repetition, as printed siddurim have it.
for sid in ("shacharit", "mincha"):
    part = next(p for sv in siddur["services"] if sv["id"] == sid for p in sv["parts"] if p["title"] == "עמידה")
    its = part["items"]
    a = next(i for i, it in enumerate(its) if bare(it["t"]).startswith("בחזרת הש ץ אומרים כאן קדושה"))
    b = next(i for i in range(a + 1, len(its)) if its[i]["k"] == "i")  # the Kedusha's first קהל וחזן
    block = its[a + 1:b]
    del its[a + 1:b]
    d = next(i for i in range(a, len(its)) if bare(its[i]["t"]).startswith("לדור ודור נגיד"))
    its[d + 1:d + 1] = [item("i", "ביחיד", None)] + block
# Arvit has no repetition, so no Kedusha.
if edit_items(siddur, "arvit", "עמידה", "בחזרת הש ץ אומרים כאן קדושה") != 1:
    sys.exit("no Kedusha instruction in Arvit")

write(siddur, "siddur_ashkenaz.json")
