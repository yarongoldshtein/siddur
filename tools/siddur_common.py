"""Shared by the build scripts of every nusach (build_siddur.py, build_ashkenaz.py, build_mizrach.py):
downloading from Sefaria, classifying paragraphs, and the Torah readings, which are the same in every nusach.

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
    path = os.path.join(CACHE, re.sub(r"[^A-Za-z0-9]+", "_", f"{ref} {version}") + ".json")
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
    s = re.sub(r"</?(span|i|em|sup|sub|u)[^>]*>", "", s)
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


def modah(html):
    """Modeh Ani with the women's word too, as one line: מוֹדֶה / מוֹדָה אֲנִי."""
    html = re.sub(r"מוֹדֶה</b>\s*<small>האשה אומרת: מוֹדָה</small>", "מוֹדֶה / מוֹדָה</b>", html)
    return html.replace("<b>מוֹדֶה אֲנִי</b>", "<b>מוֹדֶה / מוֹדָה אֲנִי</b>", 1)


def gender_slash(html):
    """Where men and women say a different word in the morning blessings, both with a slash:
    גּוֹי / גּוֹיָה, עֶבֶד / שִׁפְחָה, מוֹדֶה / מוֹדָה in אלהי נשמה."""
    html = re.sub(r"(ע[\u0591-\u05C7]*ש[\u0591-\u05C7]*נ[\u0591-\u05C7]*י )(ג[\u0591-\u05C7]*ו[\u0591-\u05C7]*י):(?:\s*<small>האשה אומרת: <b>[^<]*</b></small>)?", r"\1\2 / גּוֹיָה:", html)
    html = re.sub(r"(ע[\u0591-\u05C7]*ש[\u0591-\u05C7]*נ[\u0591-\u05C7]*י )(ע[\u0591-\u05C7]*ב[\u0591-\u05C7]*ד):(?:\s*<small>האשה אומרת: <b>[^<]*</b></small>)?", r"\1\2 / שִׁפְחָה:", html)
    html = html.replace("מוֹדֶה <small>(<small>האשה אומרת</small> מוֹדָה)</small> אֲנִי", "מוֹדֶה / מוֹדָה אֲנִי")
    if bare(html).startswith("אלהי נשמה"):
        html = html.replace("מוֹדֶה אֲנִי", "מוֹדֶה / מוֹדָה אֲנִי", 1)
    return html


def bare(html):
    """The words of a paragraph without tags, points and punctuation, for finding it by its opening."""
    s = re.sub(r"[\u0591-\u05C7]", "", re.sub(r"<[^>]+>", " ", html)).replace("\u05BE", " ")
    return " ".join(re.sub(r"[^\u05D0-\u05EA ]", " ", s).split())


def edit_items(siddur, service, title, words, change=None):
    """The paragraphs of a part that start with these words: changed, or removed when change is None.
    Returns how many there were."""
    sv = next(s for s in siddur["services"] if s["id"] == service)
    part = next(p for p in sv["parts"] if p["title"] == title)
    hit = [it for it in part["items"] if bare(it["t"]).startswith(words)]
    if change is None:
        part["items"] = [it for it in part["items"] if not any(it is h for h in hit)]
    else:
        for it in hit:
            change(it)
    return len(hit)


def insert_before(siddur, service, title, words, new, nth=1):
    """Puts an item before the nth paragraph of a part that starts with these words."""
    sv = next(s for s in siddur["services"] if s["id"] == service)
    part = next(p for p in sv["parts"] if p["title"] == title)
    ats = [i for i, it in enumerate(part["items"]) if bare(it["t"]).startswith(words)]
    at = ats[nth - 1] if len(ats) >= nth else None
    if at is None:
        sys.exit(f"no paragraph {service} / {title} / {words}")
    part["items"].insert(at, new)


def flatten(text):
    """The paragraphs of a section, in order, also when Sefaria nests them in sub-lists."""
    out = []
    for t in text:
        out += flatten(t) if isinstance(t, list) else [t]
    return out


def items(section, version=METSUDAH, lo=0, hi=None, conds=None, skip=(), override=None, book="Siddur Sefard",
          transform=None):
    """Paragraphs lo..hi (inclusive) of a section, with conditions by index range.
    transform: applied to each paragraph's HTML before it is classified."""
    text = flatten(fetch(section, version, book))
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
        raw = clean(transform(str(text[i])) if transform else str(text[i]))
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


# Instructions that open what the chazan and the congregation say together.
COMMUNAL = re.compile(r"חזן|ש ץ|שליח|צבור|ציבור|קהל|עונין|עונים")
# Passages said only with a minyan, each Kaddish and ברכו with its answer: their first paragraphs, then the rest.
MINYAN_START = ("יתגדל ויתקדש", "ברכו את יהוה", "ואומר החזן ברכו", "ואומר החזן רבנן ברכו", "אומרים ברכו")
MINYAN_REST = ("יהא שמה רבא", "בעלמא דיברא", "יתברך וישתבח", "לעלא", "תתקבל", "יהא שלמא רבא", "על ישראל ועל רבנן",
               "עושה שלום", "עשה שלום", "ברוך יהוה המברך", "ואומר החזן ברוך", "ועונים הקהל ברוך", "והקהל עונים ברוך", "יפסע שלש פסיעות")


def mark_gaps(items):
    """Marks extra space before and after the chazan's parts: ברכו, each Kaddish, and every instruction for the chazan or
    the congregation. Notes are skipped over, since they are often hidden."""
    in_run = minyan = False
    for it in items:
        if it["k"] == "n":
            continue
        b = bare(it["t"])
        said = it["k"] == "p" and (b.startswith(MINYAN_START) or minyan and b.startswith(MINYAN_REST))
        # An instruction inside a Kaddish (בחנוכה עד כאן) doesn't end it.
        member = said or (it["k"] == "i" and (minyan or bool(COMMUNAL.search(b))))
        if member != in_run and (member or minyan):
            it["g"] = 1
        if not member:
            minyan = False
        minyan = minyan or said
        in_run = member


# Plurals in the instructions and notes written with a final nun, as in the language of the Sages; given the final
# mem of today's Hebrew. Not Aramaic (מפקין, דרחמין), תפילין, תשלומין, or words whose nun belongs to the root.
NUN_PLURALS = """אומרין ואומרין דפין המזיקין הסדורין והולכין וחולצין חולצין וכופלין וכשמוציאין ומגביהין ומכניסין ומעוררין
ומפטירין ומתפללין מתפללין ונפטרין ועונין וקוראין וקורין קורין יכולין כשפותחין כשקורין מבינין מדלגין מוסיפין
מוציאין מחזירין ומחזירין מכירין מסירין מקפידין מתחילין נוהגין שנוהגין נופלין צריכין רגילין שוחין שמוציאין
שמכניסין שמלין שמניחין שקרבין מברכין שמסיימין תמידין""".split()
NUN_PLURAL = re.compile(r"(?<![\u05D0-\u05EA\u0591-\u05C7])(" + "|".join(w[:-2] for w in NUN_PLURALS) + r")ין(?![\u05D0-\u05EA\u0591-\u05C7])")


def mark_kedusha_end(items):
    """Puts "עד כאן הקדושה" after the Kedusha of the chazan's repetition, before אתה קדוש of one praying alone,
    with space after it. Where the chazan says לדור ודור instead, אתה קדוש is marked as said alone."""
    starts = [i for i, it in enumerate(items) if it["k"] == "p" and bare(it["t"]).startswith(("נקדישך", "נקדש את שמך", "נקדש אתשמך", "כתר יתנו"))]
    if not starts:
        return
    end = next((i for i in range(starts[0], len(items)) if bare(items[i]["t"]).startswith("אתה קדוש ושמך קדוש")), None)
    if end is None:
        sys.exit("no אתה קדוש after the Kedusha")
    at = end
    while items[at - 1]["k"] == "h" or items[at - 1]["k"] == "i" and bare(items[at - 1]["t"]) == "ביחיד":
        at -= 1
    l_dor = any(bare(it["t"]).startswith(("חזן לדור ודור", "לש ץ לדור ודור", "לדור ודור נגיד")) for it in items[starts[0]:at])
    if l_dor and at == end:
        items.insert(end, item("i", "ביחיד:", None))
    items[at]["g"] = 1
    items.insert(at, item("i", "עד כאן הקדושה.", None))


def write(siddur, name):
    """Writes app/src/main/assets/<name> and prints a summary."""
    out = os.path.join(ROOT, "app", "src", "main", "assets", name)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    for sv in siddur["services"]:
        for p in sv["parts"]:
            mark_kedusha_end(p["items"])
            mark_gaps(p["items"])
            for it in p["items"]:
                if it["k"] in "in":
                    it["t"] = NUN_PLURAL.sub(r"\1ים", it["t"])
                    it["t"] = re.sub(r"(?<![\u05D0-\u05EA\u0591-\u05C7])תחנה(?![\u05D0-\u05EA\u0591-\u05C7])", "תחינה", it["t"])  # full spelling
                it["t"] = gender_slash(it["t"])
    with open(out, "w", encoding="utf-8") as f:
        json.dump(siddur, f, ensure_ascii=False, separators=(",", ":"))
    for s in siddur["services"]:
        kinds = {}
        for p in s["parts"]:
            for it in p["items"]:
                kinds[it["k"]] = kinds.get(it["k"], 0) + 1
        print(s["title"], len(s["parts"]), "parts", kinds)
    print("wrote", out, os.path.getsize(out), "bytes")
