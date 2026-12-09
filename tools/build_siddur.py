#!/usr/bin/env python3
"""Builds app/src/main/assets/siddur_sefard.json from the Sefaria texts of Siddur Sefard.

Sources (on Sefaria, https://www.sefaria.org/Siddur_Sefard):
  * "The Metsudah siddur, 1981" (CC-BY) for the three weekday services.
  * "Torat Emet 357" (CC-BY-NC) for what the Metsudah version on Sefaria does not
    have: Hallel, Hoshanot, the Torah readings, and Mussaf for Rosh Chodesh and Chol HaMoed.
  * "Tanach with Nikkud" (public domain) for the Tisha B'Av morning reading and haftara.

Usage:
  python3 tools/build_siddur.py          # downloads into tools/.cache once, then builds

The other nusachim: tools/build_ashkenaz.py and tools/build_mizrach.py.
"""
from siddur_common import *  # noqa: F401,F403


# ---------------------------------------------------------------- Hoshanot
hosh = te("Sukkot, First Day & Chol HaMoed")
# HOSH1..HOSH6: למען אמתך, אבן שתיה, אום אני חומה, אדון המושיע, אערוך שועי, אל למושעות
hoshanot = items("Sukkot, First Day & Chol HaMoed", TORAT_EMET, lo=1, hi=35, skip={6, 11, 16, 21, 26, 31}, conds={
    (1, 5): "!HOSHANA_RABBA", (7, 10): "HOSH1", (12, 15): "HOSH2", (17, 20): "HOSH3",
    (22, 25): "HOSH4", (27, 30): "HOSH5", (32, 35): "HOSH6",
})
for it in hoshanot:
    if it.get("c", "").startswith("HOSH"):
        it["x"] = 1
hoshana_rabba = items("Sukkot, Hoshana Rabba", TORAT_EMET, lo=1, hi=45)
beating = items("Sukkot, Hoshana Rabba", TORAT_EMET, lo=46, hi=48)

# ---------------------------------------------------------------- Mussaf
birkat_kohanim = [(it["k"], it["t"], None) for it in items("Weekday Shacharit, Amidah", lo=108, hi=114)]
seasons = [("p", "מוֹרִיד הַטָּל.", "MORID_TAL"), ("p", "מַשִּׁיב הָרוּחַ וּמוֹרִיד הַגֶּשֶׁם.", "MASHIV")]
festival_mussaf = fetch("Holidays, Yom Tov Musaf Amidah", TORAT_EMET)
continuation = clean(festival_mussaf[26])
# "בשמיני עצרת: שמיני חג עצרת הזה, נעשה ונקריב...": the words after the festival's name belong to every festival.
continuation = " ".join(re.sub(r"^<small>\s*<small>[^<]*</small>", "", continuation).split()[3:]).removesuffix("</small>")
sukkot_sacrifices = {(47 + 4 * (d - 2), 48 + 4 * (d - 2)): f"SKORBAN{d}" for d in range(2, 8)}
moed_mussaf = items("Holidays, Yom Tov Musaf Amidah", TORAT_EMET, lo=1, hi=103,
                    skip={17, 19, 24, 27, 28, *range(29, 41), 44, *range(46, 74, 4), *range(49, 74, 4), *range(70, 75)},
                    conds={
                        (8, 9): "HOSHANA_RABBA", (10, 11): "!HOSHANA_RABBA",
                        16: "PESACH", 18: "SUKKOT", 23: "PESACH", 25: "SUKKOT",
                        (41, 43): "PESACH", 45: "SUKKOT&DIASPORA", **sukkot_sacrifices,
                    }, override={
                        5: seasons,
                        7: [("i", "בחזרת הש\"ץ אומרים כתר:", None)],
                        26: [("p", continuation, None)],
                        83: [("i", "בחזרת הש\"ץ כשהוא אומר מודים, אומרים הקהל:", None)],
                        87: birkat_kohanim,
                    })
for it in moed_mussaf:
    if it.get("c", "").startswith("SKORBAN"):
        it["x"] = 1

# ---------------------------------------------------------------- Shacharit
S = "Weekday Shacharit, "

shacharit = [
    # The order of a waking person: Modeh Ani, washing and the blessings after it, the Torah blessings,
    # then tzitzit, tallit and tefillin, before going to the synagogue.
    part("השכמת הבוקר",
         items("Upon Arising, Modeh Ani", hi=2, transform=modah),
         items(S + "Morning Blessings"),
         items(S + "Blessings on Torah", hi=6)),
    part("ציצית, טלית ותפילין",
         items("Upon Arising, Modeh Ani", lo=4), items("Upon Arising, Tallit"), items("Upon Arising, Tefilin")),
    part("מה טובו ואדון עולם", items("Upon Arising, Upon Entering Synagogue")),
    part("ברכות השחר",
         items(S + "Blessings on Torah", lo=7, skip={11, 12}, conds={(19, 20): "!TISHA_BAV"}, override={10: [(
             "p", "<b>בָּרוּךְ</b> אַתָּה יְהֹוָה אֱלֹהֵֽינוּ מֶֽלֶךְ הָעוֹלָם שֶׁלֹּא עָשַֽׂנִי אִשָּׁה / שֶׁעָשַֽׂנִי כִּרְצוֹנוֹ:", None)]})),
    part("פרשת העקדה", items(S + "Morning Prayer", conds={(2, 3): "TACHANUN"})),
    part("קרבנות",
         items(S + "Korbanot", conds={(24, 25): "RC"}),
         items(S + "B'raita d'Rabi Yishmael")),
    part("פסוקי דזמרה",
         items(S + "Hodu", conds={(13, 14): "MIZMOR_LETODA"}),
         items(S + "Yishtabach", conds={(2, 3): "AYT"})),
    part("קריאת שמע וברכותיה", items(S + "The Shema")),
    part("עמידה", items(S + "Amidah", conds={
        (3, 5): "AYT", (9, 10): "MORID_TAL", (11, 12): "MASHIV", (15, 17): "AYT",
        35: "!AYT", (36, 38): "AYT", 47: "FAST",
        (55, 56): "BERACHA", (57, 58): "TAL_UMATAR", 60: "TAL_UMATAR",
        65: "!AYT", (66, 68): "AYT",
        (83, 84): "YAALEH", 85: "RC", 86: "PESACH", 87: "SUKKOT", (88, 89): "YAALEH",
        (96, 97): "ALHANISSIM", (98, 99): "CHANUKAH", (100, 101): "PURIM", 102: "ALHANISSIM",
        (103, 105): "AYT", (117, 119): "AYT",
    })),
    part("הלל", items("Rosh Chodesh, Hallel", TORAT_EMET, hi=27, skip={0}, conds={
        (5, 6): "HALLEL_SHALEM", (8, 9): "HALLEL_SHALEM", (25, 26): "RC",
    }), cond="HALLEL"),
    part("הושענות", chunk_cond("!HOSHANA_RABBA", hoshanot, quiet=True),
         chunk_cond("HOSHANA_RABBA", hoshana_rabba, quiet=True), cond="HOSHANOT"),
    part("קדיש אחרי הלל", items("Rosh Chodesh, Hallel", TORAT_EMET, lo=28, conds={
        31: "CHANUKAH", (32, 34): "!CHANUKAH",
    }), cond="HALLEL"),
    part("חבטת ערבה", beating, cond="HOSHANA_RABBA"),
    part("תחנון", items(S + "Tachanun"), cond="TACHANUN"),
    part("אבינו מלכנו", items(S + "Avinu Malkeinu", conds={
        (4, 5): "AYT", (6, 7): "FAST", (22, 27): "AYT", (28, 33): "FAST",
    }), cond="AVINU_MALKEINU"),
    part("והוא רחום ושומר ישראל",
         items(S + "For Monday & Thursday", hi=24, conds={(1, 19): "MON_THU"}), cond="TACHANUN"),
    part("חצי קדיש", items(S + "For Monday & Thursday", lo=25, hi=29), cond="!HALLEL"),
    part("קריאת התורה",
         items(S + "Torah Reading", hi=23, conds={(0, 1): "MON_THU&TACHANUN"}),
         readings,
         items(S + "Torah Reading", lo=24, hi=33),
         tisha_bav_haftara,
         items(S + "Torah Reading", lo=34, conds={(34, 39): "MON_THU&TACHANUN"}),
         items(S + "Ashrei", lo=23, hi=29), cond="TORAH"),
    part("אשרי ובא לציון", items(S + "Ashrei", hi=22, conds={(1, 3): "LAMNATZEACH", (20, 22): "!MUSSAF"})),
    part("מוסף לראש חודש", items("Rosh Chodesh, Mussaf", TORAT_EMET, hi=43, skip={0, 1}, conds={
        (21, 24): "CHANUKAH",
    }, override={
        6: [("p", "מוֹרִיד הַטָּל.", "MORID_TAL"), ("p", "מַשִּׁיב הָרוּחַ וּמוֹרִיד הַגֶּשֶׁם.", "MASHIV")],
        8: [("i", "בחזרת הש\"ץ אומרים כתר:", None)],
        19: [("i", "בחזרת הש\"ץ כשהוא אומר מודים, אומרים הקהל:", None)],
        21: [("i", "בחנוכה אומרים כאן על הניסים:", None)],
        26: birkat_kohanim,
    }), cond="RC&MUSSAF"),
    part("מוסף לחול המועד", moed_mussaf, cond="CHOL_HAMOED&MUSSAF"),
    part("שיר של יום",
         items(S + "Beit Yaakov", conds={1: "TACHANUN"}),
         items(S + "Song of the Day", conds={
             (1, 4): "DOW1", (5, 8): "DOW2", (9, 12): "DOW3", (13, 16): "DOW4", (17, 20): "DOW5", (21, 23): "DOW6",
         }),
         chunk_cond("RC", items(S + "Barchi Nafshi"))),
    part("מזמור לבית האבל וקדיש", items(S + "L'David Hashem", lo=3, conds={(3, 7): "MOURNER"})),
    part("קוה ועלינו", items(S + "Kaveh"), items(S + "Aleinu")),
    part("לדוד ה' אורי", items(S + "L'David Hashem", hi=2), cond="ELUL"),
]

# ---------------------------------------------------------------- Mincha
M = "Weekday Mincha, "

mincha = [
    part("קרבנות", items(M + "Korbanot", hi=21)),
    part("אשרי", items(M + "Korbanot", lo=22, hi=22)),
    part("קריאת התורה",
         items("Weekday Mincha, Torah Reading for Fast Day", TORAT_EMET, lo=1, hi=1),
         items(S + "Torah Reading", lo=3, hi=23),
         fast_mincha,
         items(S + "Torah Reading", lo=31, hi=33),
         fast_haftara,
         items(S + "Ashrei", lo=23, hi=29), cond="TORAH"),
    part("חצי קדיש", items(M + "Korbanot", lo=23)),
    part("עמידה", items(M + "Amidah", conds={
        (3, 5): "AYT", (9, 10): "MORID_TAL", (11, 12): "MASHIV", (15, 17): "AYT",
        35: "!AYT", (36, 38): "AYT", (47, 48): "FAST",
        (53, 54): "BERACHA", (55, 56): "TAL_UMATAR",
        62: "!AYT", (63, 65): "AYT",
        (72, 74): "TISHA_BAV", 75: "!TISHA_BAV", (80, 81): "FAST",
        (85, 86): "YAALEH", 87: "RC", 88: "PESACH", 89: "SUKKOT", (90, 91): "YAALEH",
        (98, 99): "ALHANISSIM", (100, 101): "CHANUKAH", (102, 103): "PURIM", 104: "ALHANISSIM",
        (105, 107): "AYT", (109, 116): "FAST", (119, 121): "AYT",
    })),
    part("תחנון", items(M + "Tachanun", hi=11), cond="TACHANUN"),
    part("אבינו מלכנו", items(M + "Avinu Malkeinu", conds={
        (4, 5): "AYT", (6, 7): "FAST", (22, 27): "AYT", (28, 33): "FAST",
    }), cond="AVINU_MALKEINU"),
    part("שומר ישראל", items(M + "Tachanun", lo=12, hi=16), cond="TACHANUN"),
    part("קדיש ועלינו", items(M + "Tachanun", lo=17, conds={(32, 34): "ELUL", (35, 36): "MOURNER"})),
]

# ---------------------------------------------------------------- Arvit
A = "Weekday Maariv, "

omer_days = {(4 + d - 1): f"OMER{d}" for d in range(1, 50)}

arvit = [
    part("קריאת שמע וברכותיה", items(A + "The Shema")),
    part("עמידה", items(A + "Amidah", hi=96, conds={
        (3, 5): "AYT", (9, 10): "MORID_TAL", (11, 12): "MASHIV", (15, 17): "AYT",
        21: "!AYT", (22, 24): "AYT", 27: "HAVDALAH",
        (39, 40): "BERACHA", (41, 42): "TAL_UMATAR", 44: "TAL_UMATAR",
        49: "!AYT", (50, 52): "AYT",
        (65, 66): "YAALEH", 67: "RC", 68: "PESACH", 69: "SUKKOT", 70: "YAALEH",
        (75, 76): "ALHANISSIM", (77, 78): "CHANUKAH", (79, 80): "PURIM", 81: "ALHANISSIM",
        (82, 84): "AYT", (88, 90): "AYT",
    })),
    part("קדיש ושיר למעלות", items(A + "Amidah", lo=97, hi=110), cond="!MOTZASH"),
    part("ויהי נועם", items(A + "Motzaei Shabbat", hi=16), cond="MOTZASH"),
    part("עלינו",
         chunk_cond("!MOTZASH", items(A + "Amidah", lo=111), quiet=True),
         chunk_cond("MOTZASH", items(A + "Motzaei Shabbat", lo=17), quiet=True)),
    part("ספירת העומר", items(A + "Sefirat HaOmer", conds=omer_days), cond="OMER"),
]

siddur = {
    "sources": [
        {"title": "סידור מצודה (נוסח ספרד), 1981", "license": "CC-BY",
         "url": "https://www.sefaria.org/Siddur_Sefard", "parts": "שחרית, מנחה וערבית"},
        {"title": "תורת אמת 357", "license": "CC-BY-NC",
         "url": "http://www.toratemetfreeware.com",
         "parts": "הלל, הושענות, קריאת התורה, ומוסף לראש חודש ולחול המועד"},
        {"title": "תנ\"ך מנוקד", "license": "נחלת הכלל",
         "url": "https://www.sefaria.org/texts/Tanakh", "parts": "קריאת התורה וההפטרה לתשעה באב בשחרית"},
    ],
    "services": [
        {"id": "shacharit", "title": "שחרית", "parts": shacharit},
        {"id": "mincha", "title": "מנחה", "parts": mincha},
        {"id": "arvit", "title": "ערבית", "parts": arvit},
    ],
}

# ---------------------------------------------------------------- Following the printed order
# Paragraphs this nusach's printed siddur doesn't have, by service, part and opening words.
DROP = [
    ("shacharit", "מה טובו ואדון עולם", "נכון לומר בבוקר קודם התפילה"),
    ("shacharit", "מה טובו ואדון עולם", "הריני מקבל עלי מצות עשה"),
    ("shacharit", "קרבנות", "יהי רצון מלפניך יהוה אלהינו ואלהי אבותינו אם נתחיבתי חטאת"),
    ("shacharit", "קרבנות", "יהי רצון מלפניך יהוה אלהינו ואלהי אבותינו אם נתחיבתי אשם"),
    ("shacharit", "קרבנות", "יהי רצון כאלו הקרבתי עולה"),
    ("shacharit", "קרבנות", "יהי רצון כאלו הקרבתי תודה"),
    ("shacharit", "קרבנות", "יהי רצון כאלו הקרבתי שלמים"),
    ("shacharit", "הלל", "יש נוהגין לומר בר ח אחר הלל"),
    ("shacharit", "הלל", "ואברהם זקן בא בימים"),
    ("shacharit", "הלל", "זבדיה ישמרנו ויחינו"),
    ("shacharit", "מוסף לחול המועד", "והחזן מסיים ברוך אתה יהוה שאותך"),
    ("shacharit", "עמידה", "תפלה שיתפלל על מזונו"),
    ("shacharit", "עמידה", "אתה הוא יהוה האלהים הזן ומפרנס"),
]
# Paragraphs it prints in small letters: instructions to some, personal requests, the chazzan's parts.
SMALL = [
    ('shacharit', 'ציצית, טלית ותפילין', 'יהי רצון מלפניך יהוה אלהי'),
    ('shacharit', 'ציצית, טלית ותפילין', 'לשם יחוד קודשא בריך הוא'),
    ('shacharit', 'ציצית, טלית ותפילין', 'ומחכמתך אל עליון תאציל עלי'),
    ('shacharit', 'פרשת העקדה', 'אלהינו ואלהי אבותינו זכרנו בזכרון'),
    ('shacharit', 'פרשת העקדה', 'רבונו של עולם כמו שכבש'),
    ('shacharit', 'קרבנות', 'יהי רצון מלפניך יהוה אלהינו ואלהי אבותינו שתרחם'),
    ('shacharit', 'קרבנות', 'יהי רצון מלפניך יהוה אלהינו ואלהי אבותינו שתהא'),
    ('shacharit', 'קרבנות', 'אביי הוה מסדר סדר המערכה'),
    ('shacharit', 'קרבנות', 'רבון העולמים אתה צויתנו להקריב'),
    ('shacharit', 'עמידה', 'יהי רצון מלפניך יהוה אלהינו'),
    ('shacharit', 'עמידה', 'ועל הנסים ועל הפרקן ועל'),
    ('shacharit', 'עמידה', 'בימי מתתיהו בן יוחנן כהן'),
    ('shacharit', 'עמידה', 'בימי מרדכי ואסתר בשושן הבירה'),
    ('shacharit', 'עמידה', 'אלהינו ואלהי אבותינו ברכנו בברכה'),
    ('shacharit', 'עמידה', 'ישא יהוה פניו אליך וישם'),
    ('shacharit', 'עמידה', 'אדיר במרום שוכן בגבורה אתה'),
    ('shacharit', 'הושענות', 'לך יהוה הגדלה והגבורה והתפארת'),
    ('shacharit', 'והוא רחום ושומר ישראל', 'יהוה אלהי ישראל שוב מחרון'),
    ('shacharit', 'מוסף לראש חודש', 'כי שם יהוה אקרא הבו'),
    ('shacharit', 'מוסף לראש חודש', 'בימי מתתיהו בן יוחנן כהן'),
    ('shacharit', 'מוסף לראש חודש', 'אלהינו ואלהי אבותינו ברכנו בברכה'),
    ('shacharit', 'מוסף לראש חודש', 'אדיר במרום שוכן בגבורה אתה'),
    ('shacharit', 'מוסף לראש חודש', 'יהי רצון מלפניך יהוה אלהי'),
    ('shacharit', 'מוסף לראש חודש', 'יהי רצון מלפניך יהוה אלהינו'),
    ('shacharit', 'מוסף לראש חודש', 'וערבה ליהוה מנחת יהודה וירושלים'),
    ('shacharit', 'מוסף לחול המועד', 'כי שם יהוה אקרא הבו'),
    ('shacharit', 'מוסף לחול המועד', 'אלהינו ואלהי אבותינו ברכנו בברכה'),
    ('shacharit', 'מוסף לחול המועד', 'אדיר במרום שוכן בגבורה אתה'),
    ('shacharit', 'מוסף לחול המועד', 'יהי רצון מלפניך יהוה אלהי'),
    ('shacharit', 'מוסף לחול המועד', 'יהי רצון מלפניך יהוה אלהינו'),
    ('shacharit', 'מוסף לחול המועד', 'וערבה ליהוה מנחת יהודה וירושלים'),
    ('shacharit', 'שיר של יום', 'היום יום ראשון בשבת שבו'),
    ('shacharit', 'שיר של יום', 'היום יום שני בשבת שבו'),
    ('shacharit', 'שיר של יום', 'היום יום שלישי בשבת שבו'),
    ('shacharit', 'שיר של יום', 'היום יום רביעי בשבת שבו'),
    ('shacharit', 'שיר של יום', 'היום יום חמישי בשבת שבו'),
    ('shacharit', 'שיר של יום', 'היום יום ששי בשבת שבו'),
    ('shacharit', 'מזמור לבית האבל וקדיש', 'למנצח לבני קרח מזמור שמעו'),
    ('shacharit', 'מזמור לבית האבל וקדיש', 'מכתם לדוד שמרני אל כיחסיתי'),
    ('shacharit', 'קוה ועלינו', 'אל תירא מפחד פתאם ומשאת'),
    ('mincha', 'קרבנות', 'יהי רצון מלפניך יהוה אלהינו'),
    ('mincha', 'קרבנות', 'אתה סתר לי מצר תצרני'),
    ('mincha', 'עמידה', 'עננו יהוה עננו ביום צום'),
    ('mincha', 'עמידה', 'ועל הנסים ועל הפרקן ועל'),
    ('mincha', 'עמידה', 'בימי מתתיהו בן יוחנן כהן'),
    ('mincha', 'עמידה', 'בימי מרדכי ואסתר בשושן הבירה'),
    ('mincha', 'עמידה', 'אלהינו ואלהי אבותינו ברכנו בברכה'),
    ('mincha', 'עמידה', 'אדיר במרום שוכן בגבורה אתה'),
    ('mincha', 'עמידה', 'יהי רצון מלפניך יהוה אלהינו'),
    ('mincha', 'קדיש ועלינו', 'אל תירא מפחד פתאם ומשאת'),
    ('arvit', 'עמידה', 'ועל הנסים ועל הפרקן ועל'),
    ('arvit', 'עמידה', 'בימי מתתיהו בן יוחנן כהן'),
    ('arvit', 'עמידה', 'בימי מרדכי ואסתר בשושן הבירה'),
    ('arvit', 'עמידה', 'יהי רצון מלפניך יהוה אלהינו'),
    ('arvit', 'קדיש ושיר למעלות', 'שיר למעלות אשא עיני אל'),
    ('arvit', 'ספירת העומר', 'לשם יחוד קדשא בריך הוא'),
    ('arvit', 'ספירת העומר', 'הנני מוכן ומזמן לקים מצות'),
    ('arvit', 'ספירת העומר', 'רבונו של עולם אתה צויתנו'),
    ('arvit', 'עלינו', 'אל תירא מפחד פתאם ומשאת'),
]

# Short titles over the blessings of the morning, and the explanation between the two tefillin always shown.
TITLES = [
    ("השכמת הבוקר", "ברוך אתה יהוה אלהינו מלך העולם אשר קדשנו במצותיו וצונו על נטילת ידים", "ברכת נטילת ידיים"),
    ("השכמת הבוקר", "ברוך אתה יהוה אלהינו מלך העולם אשר יצר", "ברכת אשר יצר"),
    ("השכמת הבוקר", "אלהי נשמה", "ברכת אלהי נשמה"),
    ("השכמת הבוקר", "ברוך אתה יהוה אלהינו מלך העולם אשר קדשנו במצותיו וצונו לעסק בדברי תורה", "ברכות התורה"),
    ("השכמת הבוקר", "וידבר יהוה אל משה לאמר דבר אל אהרן", "פרשת ברכת כהנים"),
    ("ציצית, טלית ותפילין", "ברוך אתה יהוה אלהינו מלך העולם אשר קדשנו במצותיו וצונו להתעטף בציצית", "ברכת טלית"),
    ("ציצית, טלית ותפילין", "לשם יחוד קודשא בריך הוא", "הנחת תפילין", 2),  # the one before the tefillin
]
for title, words, heading, *nth in TITLES:
    insert_before(siddur, "shacharit", title, words, item("h", heading, None), *nth)
edit_items(siddur, "shacharit", "ציצית, טלית ותפילין", "ויכרוך שבע כריכות", lambda it: it.update(k="i"))
# Nusach Sefard says אשר נתן לשכוי בינה.
if edit_items(siddur, "shacharit", "ברכות השחר", "ברוך אתה יהוה אלהינו מלך העולם הנותן לשכוי",
              lambda it: it.update(t=re.sub(r"ה[\u0591-\u05C7]*נ[\u0591-\u05C7]*ו[\u0591-\u05C7]*ת[\u0591-\u05C7]*ן(?= ל)",
                                                   "אֲשֶׁר נָתַן", it["t"], count=1))) != 1:
    sys.exit("no הנותן לשכוי")
# Not in this nusach's printed siddur: (והתקין מאורות משמח עולמו אשר ברא.) in לאל ברוך נעימות.
if edit_items(siddur, "shacharit", "קריאת שמע וברכותיה", "לאל ברוך נעימות",
              lambda it: it.update(t=re.sub(r" \(ו[\u0591-\u05C7]*ה[\u0591-\u05C7]*ת[\u0591-\u05C7]*ק[^()]*\)", "", it["t"]))) != 1:
    sys.exit("no לאל ברוך נעימות")
# ברכת כהנים: a real heading, and the chazan says it only when no kohanim go up to bless.
for title in ("עמידה", "מוסף לראש חודש", "מוסף לחול המועד"):
    part = next(p for p in siddur["services"][0]["parts"] if p["title"] == title)
    its = part["items"]
    at = next(i for i, it in enumerate(its) if it["k"] == "i" and bare(it["t"]) == "שליח ציבור"
              and bare(its[i + 1]["t"]).startswith("אלהינו ואלהי אבותינו ברכנו בברכה"))
    its[at] = item("i", "שליח ציבור, כשאין כהנים עולים לדוכן:", None)
    if bare(its[at - 1]["t"]) == "ברכת כהנים":
        its[at - 1] = item("h", "ברכת כהנים", None)
    else:
        its.insert(at, item("h", "ברכת כהנים", None))
# In אלהי נצור, not the (יהי רצון... ושמח עדתך) in parentheses.
for sid in ("shacharit", "mincha", "arvit"):
    if edit_items(siddur, sid, "עמידה", "אלהי נצור", lambda it: it.update(t=re.sub(
            r"\s*\((?=י[\u0591-\u05C7]*ה[\u0591-\u05C7]*י[\u0591-\u05C7]* ר)[^()]*\)", "", it["t"], count=1))) != 1:
        sys.exit(f"no אלהי נצור in {sid}")
# The thirteen principles' names between the verses of יגדל.
for name in ["מציאות השם", "אחדות השם", "שאינו גוף", "קדמות השם", "שרק אותו ראוי לעבוד", "נבואה", "נבואת משה אמיתית",
             "תורה מן השמים", "נצחיות התורה", "השגחה", "שכר ועונש", "ביאת המשיח", "תחיית המתים"]:
    sv = siddur["services"][0]
    part = next(p for p in sv["parts"] if p["title"] == "מה טובו ואדון עולם")
    before = len(part["items"])
    part["items"] = [it for it in part["items"] if not (it["k"] == "i" and bare(it["t"]) == name)]
    if len(part["items"]) != before - 1:
        sys.exit(f"no heading {name}")

for table, change in ((DROP, None), (SMALL, lambda it: it.update(t=f"<small>{it['t']}</small>"))):
    for sid, title, words in table:
        found = edit_items(siddur, sid, title, words, change)
        if not found:
            sys.exit(f"no paragraph {sid} / {title} / {words}")

write(siddur, "siddur_sefard.json")
