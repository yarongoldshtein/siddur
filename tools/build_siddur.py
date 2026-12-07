#!/usr/bin/env python3
"""Builds app/src/main/assets/siddur.json from the Sefaria texts of Siddur Sefard.

Sources (both on Sefaria, https://www.sefaria.org/Siddur_Sefard):
  * "The Metsudah siddur, 1981" (CC-BY) for the three weekday services.
  * "Torat Emet 357" (CC-BY-NC) for what the Metsudah version on Sefaria does not
    have: Hallel, Hoshanot, the Torah readings, and Mussaf for Rosh Chodesh and Chol HaMoed.
  * "Tanach with Nikkud" (public domain) for the Tisha B'Av morning reading and haftara.

Usage:
  python3 tools/build_siddur.py          # downloads into tools/.cache once, then builds

Each paragraph gets a kind (prayer, heading, instruction or note) and, where it
is only said on some days, a condition. Conditions are evaluated by the app
(DayRules.kt). A condition is a list of identifiers joined by "&"; "!" negates.
"""
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(ROOT, "tools", ".cache")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "siddur.json")

METSUDAH = "The Metsudah siddur, 1981"
TORAT_EMET = "Torat Emet 357"
TANACH = "Tanach with Nikkud"

NIKKUD = re.compile(r"[ְ-ׇּׁׂ]")
HEBREW_LETTER = re.compile(r"[א-ת]")
TAG = re.compile(r"<[^>]+>")


def fetch(section, version, book="Siddur Sefard"):
    """Returns the list of paragraphs of one Sefaria section, cached on disk."""
    os.makedirs(CACHE, exist_ok=True)
    ref = f"{book}, {section}" if book else section
    path = os.path.join(CACHE, re.sub(r"[^A-Za-z0-9]+", "_", ref) + ".json")
    if not os.path.exists(path):
        url = ("https://www.sefaria.org/api/v3/texts/" + urllib.parse.quote(ref)
               + "?version=" + urllib.parse.quote("hebrew|" + version))
        with urllib.request.urlopen(url, timeout=60) as r:
            data = json.load(r)
        versions = data.get("versions") or []
        if not versions or not versions[0].get("text"):
            sys.exit(f"Sefaria has no text for {ref} ({version})")
        with open(path, "w", encoding="utf-8") as f:
            json.dump({"version": versions[0]["versionTitle"], "license": versions[0].get("license"),
                       "text": versions[0]["text"]}, f, ensure_ascii=False)
        time.sleep(0.3)
    with open(path, encoding="utf-8") as f:
        return json.load(f)["text"]


def plain(html):
    return TAG.sub("", html)


def pointed_ratio(html):
    """Share of Hebrew letters that carry vowel points: prayers are pointed, instructions are not."""
    text = plain(html)
    letters = HEBREW_LETTER.findall(text)
    if not letters:
        return 0.0
    return len(NIKKUD.findall(text)) / len(letters)


def unwrap(html):
    """Removes <small>/<big> tags that wrap the whole paragraph."""
    s = html.strip()
    while True:
        m = re.match(r"<(small|big)>", s)
        if not m:
            return s
        tag = m.group(1)
        depth, end = 0, -1
        for t in re.finditer(rf"</?{tag}>", s):
            depth += -1 if t.group().startswith("</") else 1
            if depth == 0:
                end = t.end()
                break
        if end != len(s):  # the opening tag closes before the end: not a wrapper
            return s
        s = s[m.end():len(s) - len(f"</{tag}>")].strip()


def clean(html):
    s = html.replace("‏", "").replace("‬", "").replace(" ", " ")
    s = re.sub(r"<br\s*/?>", "\n", s)
    s = re.sub(r"</?(span|i|sup|sub|u)[^>]*>", "", s)
    s = re.sub(r"[ \t]+", " ", s)
    return s.strip()


def classify(html):
    """prayer (p), heading (h), short instruction (i) or longer halachic note (n)."""
    s = html.strip()
    text = plain(s).strip()
    if s.startswith("<big>"):
        return "h"
    if pointed_ratio(s) >= 0.3:
        return "p"
    if not s.startswith("<small>") and len(text) < 40:
        return "h"
    return "n" if len(text) > 90 else "i"


def items(section, version=METSUDAH, lo=0, hi=None, conds=None, skip=(), override=None):
    """Paragraphs lo..hi (inclusive) of a section, with conditions by index range."""
    text = fetch(section, version)
    hi = len(text) - 1 if hi is None else hi
    conds = conds or {}
    override = override or {}
    out = []
    for i in range(lo, hi + 1):
        if i in skip:
            continue
        cond = None
        for key, c in conds.items():
            a, b = key if isinstance(key, tuple) else (key, key)
            if a <= i <= b:
                cond = c
        if i in override:
            for kind, txt, c in override[i]:
                out.append(item(kind, txt, c or cond))
            continue
        raw = clean(str(text[i]))
        kind = classify(raw)
        body = unwrap(raw) if kind in ("p", "h") else plain(unwrap(raw)).strip()
        if kind == "h":
            body = plain(body).strip()
        if not plain(body).strip():
            continue
        out.append(item(kind, body, cond))
    return out


def item(kind, text, cond):
    d = {"k": kind, "t": text}
    if cond:
        d["c"] = cond
    return d


def part(title, *chunks, cond=None):
    d = {"title": title, "items": [i for chunk in chunks for i in chunk]}
    if cond:
        d["c"] = cond
    return d


def chunk_cond(cond, chunk, quiet=False):
    """Adds a condition to every item of a chunk. Quiet items are an alternative
    version of ordinary text, so the app doesn't mark them with a label."""
    for it in chunk:
        it["c"] = cond if "c" not in it else cond + "&" + it["c"]
        if quiet:
            it["q"] = 1
    return chunk


def only_when_said(chunk):
    """Marks text that is shown only on its own day, even when the app shows every
    day-dependent passage: the Torah readings, the Hoshanot and the day's sacrifices."""
    for it in chunk:
        it["x"] = 1
    return chunk


# ---------------------------------------------------------------- Torah readings
ALIYAH = re.compile(r"<small>\s*(כהן|לוי|ישראל|שני|שלישי|רביעי)\s*</small>\s*(-\s*מפטיר)?")


def aliyot(html, cond, first="כהן", maftir=False, levi_at_bold=None):
    """One reading paragraph, split into its aliyot: a short label before each part.
    levi_at_bold: the source marks the start of the second aliyah only by this bold word (counting from 0)."""
    s = clean(html)
    if levi_at_bold:
        bold = [m.start() for m in re.finditer("<b>", s)][levi_at_bold]
        s = s[:bold] + "<small>לוי</small> " + s[bold:]
    out = []
    label, pos = first, 0
    for m in ALIYAH.finditer(s):
        out += [item("i", label, cond), item("p", s[pos:m.start()].strip(), cond)]
        label = m.group(1) + (" - מפטיר" if maftir and m.group(2) else "")
        pos = m.end()
    out += [item("i", label, cond), item("p", s[pos:].strip(), cond)]
    return [it for it in out if plain(it["t"]).strip()]


def verses(ref):
    """A range of verses from the public-domain Tanach, as one paragraph."""
    text = fetch(ref, TANACH, book=None)
    flat = []
    for v in text:
        flat += v if isinstance(v, list) else [v]
    s = " ".join(re.sub(r"\{[פס]\}", "", plain(clean(v))).strip() for v in flat)
    return re.sub(r"\s+", " ", s).replace("׀ ", "").strip()


TR = "Torah Readings, "
te = lambda section: fetch(section, TORAT_EMET)

# Monday and Thursday: the start of each parasha, in Torah order (R_P1 .. R_P54).
weekly = te(TR + "Torah Reading for Shabbat Mincha & Monday, Thursday")
mon_thu, n = [], 0
for i in range(2, len(weekly), 2):
    n += 1
    cond = f"R_P{n}"
    mon_thu += [item("h", plain(weekly[i]).strip(), cond)] + aliyot(weekly[i + 1], cond)
assert n == 54, n

rc_text = te(TR + "Torah Reading for Rosh Chodesh")[1]
rosh_chodesh = [item("h", "קריאה לראש חודש", "R_RC")] + aliyot(rc_text, "R_RC", levi_at_bold=1)
# The fourth aliyah of Rosh Chodesh Tevet is the Chanukah reading.
fourth = next(i for i, it in enumerate(rosh_chodesh) if it["t"] == "רביעי")
for it in rosh_chodesh[fourth:]:
    it["c"] = "R_RC&!CHANUKAH"

chanukah_text = te("Chanukah, Torah Reading")
chanukah = []
for day, (heading, rules, reading) in enumerate([(3, 4, 5), (6, 7, 8), (9, None, 10), (11, None, 12), (13, None, 14),
                                                 (15, None, 16), (17, None, 18), (19, 20, 21)], start=1):
    cond = f"R_CH{day}"
    chanukah.append(item("h", plain(chanukah_text[heading]).strip(), cond + "&!RC"))
    if rules:
        chanukah.append(item("i", plain(chanukah_text[rules]).strip(), cond + "&!RC"))
    body = clean(chanukah_text[reading])
    label = "כהן / שלישי" if "כהן / שלישי" in plain(body)[:20] else "כהן"
    body = re.sub(r"^(<b>)*כהן / שלישי", "", body)
    chanukah += [item("i", label, cond + "&!RC"), item("i", "רביעי", cond + "&RC"), item("p", body, cond)]

purim = [item("h", "קריאה לפורים", "R_PURIM")] + aliyot(te("Purim, Torah Reading")[1], "R_PURIM")

fast_text = te(TR + "Fast Day Torah Reading")[1]
fast_morning = [item("h", "קריאה לתענית ציבור", "R_FAST")] + aliyot(fast_text, "R_FAST")
fast_mincha = [item("h", "קריאה לתענית ציבור", None)] + aliyot(fast_text, None, maftir=True)

tisha_bav = [item("h", "קריאה לתשעה באב בשחרית", "R_TB"),
             item("i", "כהן", "R_TB"), item("p", verses("Deuteronomy 4:25-29"), "R_TB"),
             item("i", "לוי", "R_TB"), item("p", verses("Deuteronomy 4:30-35"), "R_TB"),
             item("i", "שלישי - מפטיר", "R_TB"), item("p", verses("Deuteronomy 4:36-40"), "R_TB")]

pesach_text = te(TR + "Torah Reading for Chol Hamoed Pesach")
PESACH_READINGS = ["שור או כשב", "קדש לי כל בכור", "אם כסף תלוה", "פסל לך", "במדבר סיני"]
pesach = []
for n, start in enumerate([1, 7, 13, 19, 25], start=1):
    cond = f"R_PES{n}"
    pesach += [item("h", f"קריאה לחול המועד פסח: {PESACH_READINGS[n - 1]}", cond),
               item("i", "מוציאים שני ספרי תורה, וקוראים בספר הראשון לשלושה עולים:", cond),
               item("i", plain(pesach_text[start + 2]).strip(), cond)]
    pesach += aliyot(pesach_text[start + 3], cond)
    pesach += [item("i", "רביעי, בספר השני:", cond), item("p", clean(pesach_text[start + 5]), cond)]

sukkot_text = te(TR + "Torah Reading for Chol Hamoed Sukkot")
sukkot_day = {d: clean(sukkot_text[d]) for d in range(2, 8)}  # the sacrifice of the d-th day of Sukkot
sukkot = []
for date in range(16, 22):  # in Israel every aliyah reads the day's sacrifice
    cond = f"R_SUKI{date}"
    sukkot += [item("h", "קריאה לחול המועד סוכות", cond),
               item("i", "קוראים לכל אחד מארבעת העולים:", cond), item("p", sukkot_day[date - 14], cond)]
for date in range(17, 22):  # outside Israel, the day in doubt too
    cond = f"R_SUKD{date}"
    n = date - 15
    days = [5, 6, 7, 6] if date == 21 else [n, n + 1, n + 2, n]
    sukkot.append(item("h", "קריאה לחול המועד סוכות", cond))
    for label, d in zip(["כהן", "לוי", "שלישי", "רביעי"], days):
        sukkot += [item("i", label, cond), item("p", sukkot_day[d], cond)]
        if label == "רביעי":
            sukkot.append(item("p", sukkot_day[d + 1], cond))

readings = only_when_said(mon_thu + rosh_chodesh + chanukah + purim + fast_morning + tisha_bav + pesach + sukkot)


def haftara(text, cond):
    """A haftara with the blessings before it and the weekday blessings after it."""
    blessings = items("Shabbat Morning Services, Haftarah Blessings", TORAT_EMET, hi=5)
    return chunk_cond(cond, blessings[:2] + [item("h", "הפטרה", None), item("p", text, None)] + blessings[2:]) \
        if cond else blessings[:2] + [item("h", "הפטרה", None), item("p", text, None)] + blessings[2:]


tisha_bav_haftara = only_when_said(haftara(verses("Jeremiah 8:13-9:23"), "R_TB"))
fast_haftara = haftara(clean(te(TR + "Fast Day Mincha Haftara")[1]), None)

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
    part("השכמת הבוקר", items("Upon Arising, Modeh Ani")),
    part("טלית ותפילין", items("Upon Arising, Tallit"), items("Upon Arising, Tefilin")),
    part("מה טובו ואדון עולם", items("Upon Arising, Upon Entering Synagogue")),
    part("ברכות השחר",
         items(S + "Morning Blessings"),
         items(S + "Blessings on Torah", conds={10: "MALE", (11, 12): "FEMALE", (19, 20): "!TISHA_BAV"})),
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
    part("לדוד ה' אורי וקדיש", items(S + "L'David Hashem", conds={(0, 2): "ELUL", (3, 7): "MOURNER"})),
    part("קוה ועלינו", items(S + "Kaveh"), items(S + "Aleinu")),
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
    part("ספירת העומר", items(A + "Sefirat HaOmer", conds=omer_days), cond="OMER"),
    part("עלינו",
         chunk_cond("!MOTZASH", items(A + "Amidah", lo=111), quiet=True),
         chunk_cond("MOTZASH", items(A + "Motzaei Shabbat", lo=17), quiet=True)),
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

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, "w", encoding="utf-8") as f:
    json.dump(siddur, f, ensure_ascii=False, separators=(",", ":"))

for s in siddur["services"]:
    kinds = {}
    for p in s["parts"]:
        for it in p["items"]:
            kinds[it["k"]] = kinds.get(it["k"], 0) + 1
    print(s["title"], len(s["parts"]), "parts", kinds)
print("wrote", OUT, os.path.getsize(OUT), "bytes")
