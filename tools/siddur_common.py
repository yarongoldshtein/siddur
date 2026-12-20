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

from public_domain import overlay as public_domain
import kaddish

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


def unglue(html):
    """The source runs some aliyah labels into the next verse (קטרת:לויפר): make them labels aliyot() sees."""
    return re.sub(r":\s*(לוי|ישראל|שלישי|רביעי)(?=[א-ת])", r": <small>\1</small> ", html)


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
    body = unglue(clean(chanukah_text[reading]))
    label = "כהן / שלישי" if "כהן / שלישי" in plain(body)[:20] else "כהן"
    body = re.sub(r"^(<b>)*כהן / שלישי", "", body)
    split = aliyot(body, cond, first=label)
    for it in split:
        if it["k"] == "i":
            it["c"] = cond + "&!RC"
    # On Rosh Chodesh Tevet the whole reading is the fourth aliyah.
    chanukah += split[:1] + [item("i", "רביעי", cond + "&RC")] + split[1:]

purim = [item("h", "קריאה לפורים", "R_PURIM")] + aliyot(unglue(te("Purim, Torah Reading")[1]), "R_PURIM")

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
MINYAN_START = ("יתגדל ויתקדש", "קדיש יתום יתגדל", "חזן ברכו את יהוה", "ברכו את יהוה", "ואומר החזן ברכו", "ואומר החזן רבנן ברכו", "אומרים ברכו")
MINYAN_REST = ("יהא שמה רבא", "קהל וחזן ברוך יהוה המברך", "בעלמא דיברא", "יתברך וישתבח", "לעלא", "תתקבל", "יהא שלמא רבא", "על ישראל ועל רבנן",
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
שמכניסין שמלין שמניחין שקרבין מברכין שמסיימין תמידין חייבין מזמנין""".split()
NUN_PLURAL = re.compile(r"(?<![\u05D0-\u05EA\u0591-\u05C7])(" + "|".join(w[:-2] for w in NUN_PLURALS) + r")ין(?![\u05D0-\u05EA\u0591-\u05C7])")


KEDUSHA_STARTS = ("נקדישך", "נקדש את שמך", "נקדש אתשמך", "כתר יתנו")


def mark_kedusha_end(items):
    """Puts "עד כאן הקדושה" after the Kedusha of the chazan's repetition, before אתה קדוש of one praying alone,
    with space after it. Where the chazan says לדור ודור instead, אתה קדוש is marked as said alone."""
    starts = [i for i, it in enumerate(items) if it["k"] == "p" and bare(it["t"]).startswith(KEDUSHA_STARTS)]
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


# Instructions for the chazan or the congregation; not ones that only name a public fast (בתענית ציבור).
CHAZAN = re.compile(r"חזן|ש ץ|שליח ציבור|שליח צבור|קהל|עונין|עונים|הציבור|הצבור")
TORAH_PARTS = ("קריאת התורה", "ספר תורה")


def mark_minyan(part_):
    """Marks what is said only with a minyan ("m": 1), hidden for one praying alone: each Kaddish and ברכו with
    their answers, the Kedusha of the repetition, ברכת כהנים and מודים דרבנן, the chazan's and congregation's
    instructions, and the Torah reading. A part with nothing else is marked as a whole. Before the thirteen
    attributes, one praying alone is told to say them as a reading ("m": 2, shown only then)."""
    items = part_["items"]
    if part_["title"] in TORAH_PARTS:
        part_["m"] = 1
        return
    # Each Kaddish and ברכו, as in mark_gaps.
    minyan, pending = False, []
    for it in items:
        if it["k"] == "n":
            continue
        b = bare(it["t"])
        said = it["k"] == "p" and (b.startswith(MINYAN_START) or minyan and b.startswith(MINYAN_REST))
        if said:
            for x in pending + [it]:  # an instruction inside the Kaddish (עד כאן אומרים בחנוכה)
                x["m"] = 1
            pending = []
        elif minyan and it["k"] == "i":
            pending.append(it)
            continue
        elif it["k"] != "h":
            minyan, pending = False, []
        minyan = minyan or said
    # What the chazan adds in the repetition, after the instruction that says so.
    for i, it in enumerate(items):
        if it["k"] == "h" and "בחזרת" in bare(it["t"]):
            it["m"] = 1
        elif it["k"] == "i" and re.search("בחזרת|בחזרה|אומר כאן הש ץ", bare(it["t"])):
            if it.get("c"):  # what the chazan says on some days: the paragraphs after it with the same condition
                for x in items[i + 1:]:
                    if x.get("c") != it["c"]:
                        break
                    x["m"] = 1
            else:
                nxt = next((x for x in items[i + 1:] if x["k"] == "p"), None)
                if nxt is not None:
                    nxt["m"] = 1
    # The Kedusha of the repetition, from the instruction before it to "עד כאן הקדושה".
    starts = [i for i, it in enumerate(items) if it["k"] == "p" and bare(it["t"]).startswith(KEDUSHA_STARTS)]
    if starts:
        a = starts[0]
        while a > 0 and items[a - 1]["k"] in "hi" and bare(items[a - 1]["t"]) != "ביחיד":
            a -= 1
        end = next(i for i in range(a, len(items)) if bare(items[i]["t"]) == "עד כאן הקדושה")
        for it in items[a:end + 1]:
            it["m"] = 1
    # ברכת כהנים in the repetition, by the kohanim or the chazan: everything after the blessing הטוב שמך up to
    # the last blessing (שים שלום, or שלום רב where only a fast day has ברכת כהנים at Mincha).
    blessing = [i for i, it in enumerate(items) if "ברכנו בברכה המשלשת" in bare(it["t"])]
    if blessing:
        a = max(i for i, it in enumerate(items[:blessing[0]]) if "הטוב שמך ולך נאה להודות" in bare(it["t"])) + 1
        b = next(j for j in range(blessing[0], len(items)) if items[j]["k"] in "hp"
                 and bare(items[j]["t"]).startswith(("שים שלום", "שלום רב", "לתענית ציבור שים שלום"))
                 or items[j]["k"] == "h" and bare(items[j]["t"]) == "שלום")
        for x in items[a:b]:
            x["m"] = 1
    # מודים דרבנן, which the congregation says as the chazan bows, and the note about it before.
    for i, it in enumerate(items):
        b = bare(it["t"])
        if it["k"] == "p" and b.startswith("מודים אנחנו לך") and "אלהי כל בשר" in b:
            it["m"] = 1
            if i > 0 and items[i - 1]["k"] in "nh":  # the note about it, or its heading
                items[i - 1]["m"] = 1
    for it in items:
        if it["k"] == "i" and CHAZAN.search(bare(it["t"])):
            it["m"] = 1
    # The thirteen attributes: alone, as a reading.
    for i, it in enumerate(items):
        if it["k"] == "p" and bare(it["t"]).startswith("ויעבר יהוה על פניו"):
            items.insert(i, {"k": "i", "t": "ביחיד אומרים את שלוש עשרה המידות כקורא בתורה, בניגון הטעמים.", "m": 2})
            break
    if all(it.get("m") == 1 for it in items if it["k"] != "n"):
        part_["m"] = 1


def modern_spelling(text):
    """Instructions and notes: plurals with a final mem, and תחינה in full."""
    text = NUN_PLURAL.sub(r"\1ים", text)
    return re.sub(r"(?<![\u05D0-\u05EA\u0591-\u05C7])תחנה(?![\u05D0-\u05EA\u0591-\u05C7])", "תחינה", text)


# Instructions that only name the season: the label on the passage already says it.
SEASON_ONLY = {"בחורף", "בקיץ", "בימות הגשמים", "בימות החמה"}
SEASONS = {"MASHIV", "MORID_TAL", "TAL_UMATAR", "BERACHA"}
SEASON_PREFIX = re.compile(r"^(<[^>]+>)*(בימות הגשמים|בימות החמה|בחורף|בקיץ):\s*")


def plain_notes_and_seasons(items):
    """Every note in its plain rewording, and no season-only instruction next to a season's label."""
    from notes_rewrite import REWRITE
    out = []
    for it in items:
        if it["k"] == "n":
            new = REWRITE.get(bare(modern_spelling(it["t"])))  # keyed by the text as it was printed before
            if new is None:
                sys.exit(f"note not reworded in notes_rewrite.py: {bare(it['t'])[:80]}")
            it["t"] = new
        if it.get("c") in SEASONS:
            if it["k"] == "i" and bare(it["t"]) in SEASON_ONLY:
                continue
            it["t"] = re.sub(r"^<small>\s*</small>\s*", "", SEASON_PREFIX.sub(lambda m: m.group(1) or "", it["t"]))
        out.append(it)
    items[:] = out


MODIM_DERABANAN = "מודים דרבנן"


def is_modim_derabanan(html):
    """Modim deRabanan (the congregation's Modim in the repetition), not the Amidah's own Modim."""
    words = bare(html)
    return "מודים אנחנו לך שאתה" in words and "אל ההודאות" in words


def mark_modim_derabanan(items):
    """Every nusach prints Modim deRabanan the same way: small and grey (like the instructions,
    since the congregation says it quietly) under its own heading "מודים דרבנן"."""
    i = 0
    while i < len(items):
        it = items[i]
        if it["k"] != "p" or not is_modim_derabanan(it["t"]):
            i += 1
            continue
        # A title inside the paragraph (Edot HaMizrach) moves to the heading item.
        text = re.sub(r"^\s*(<small>\s*)?(<b>\s*)?" + MODIM_DERABANAN + r":?\s*(</b>\s*)?(</small>)?\s*\n?", "", it["t"])
        it["t"] = text if text.startswith("<small>") and text.endswith("</small>") and text.count("<small>") == 1 \
            else "<small>" + text + "</small>"
        # The heading goes above the instructions that introduce the passage.
        start = i
        while start > 0 and items[start - 1]["k"] in "ni" and "מודים" in bare(items[start - 1]["t"]) \
                and not bare(items[start - 1]["t"]).startswith(MODIM_DERABANAN):
            start -= 1
        heading = {"k": "h", "t": MODIM_DERABANAN}
        for key in ("c", "m"):
            if it.get(key):
                heading[key] = it[key]
        before = items[start - 1] if start > 0 else None
        if before and before["k"] in "hi" and bare(before["t"]).startswith(MODIM_DERABANAN):
            items[start - 1] = {**before, **heading}  # an existing title: same text and kind everywhere
        else:
            items.insert(start, heading)
            i += 1
        i += 1


REPETITION = "חזרת הש\"ץ"

# "בחזרת הש"ץ" in an instruction says nothing inside the repetition itself.
SAID_HERE = re.compile(r'בחזרת הש"ץ(?: במוסף של חול המועד)? אומרים(?: כאן)?(?: ([^:<\n]+))?:?')


def within_repetition(items):
    """Instructions as they read inside the repetition: without "בחזרת הש"ץ (אומרים כאן)"; what one names
    ("קדושה", "כתר") becomes a heading unless one is already there."""
    out = []
    for i, it in enumerate(items):
        t = it["t"]
        m = SAID_HERE.fullmatch(t.strip())
        if m and it["k"] in "ih":
            nxt = items[i + 1] if i + 1 < len(items) else None
            named = m.group(1)
            if named and named.strip() not in ("ברכת כהנים",) and not (nxt and nxt["k"] == "h") and \
                    not (out and out[-1]["k"] in "hi" and bare(out[-1]["t"]) == "קדושה"):
                out.append({**it, "k": "h", "t": named.strip()})
            continue
        t = re.sub(r'\s*\n*\s*בחזרת הש"ץ אומרים\s*$', "", t)  # a heading "קדושה" with it
        t = t.replace('בחזרת הש"ץ כשהוא אומר מודים', 'כשהש"ץ אומר מודים')
        t = t.replace('בחזרת הש"ץ כשהחזן אומר מודים', 'כשהחזן אומר מודים')
        t = t.replace('בחזרת הש"ץ אומרים ברכת כהנים, אם', 'אם')
        t = t.replace("השליח ציבור אומר בחזרה", "השליח ציבור אומר")
        out.append({**it, "t": t})
    return out


def compact(html):
    return bare(html).replace(" ", "")


def is_amidah(part_):
    return part_["title"] == "עמידה" or part_["title"].startswith("מוסף ל")


def anenu_for_chazan(siddur):
    """The chazan's עננו, said as a blessing of its own: the nusach's printed one, or the quiet one with its
    closing blessing where the source prints only an instruction."""
    texts = [it for sv in siddur["services"] for p in sv["parts"] if is_amidah(p) for it in p["items"]
             if it["k"] == "p" and bare(it["t"]).startswith("עננו")]
    printed = next((it for it in texts if it.get("m") == 1), None)
    if printed:
        return printed["t"]
    quiet = texts[0]["t"]
    blessing = next(it["t"] for sv in siddur["services"] for p in sv["parts"] if is_amidah(p) for it in p["items"]
                    if it["k"] == "p" and compact(it["t"]).startswith("ברוךאתהיהוההמברךאתעמו"))
    baruch = " ".join(TAG.sub("", blessing).split()[:3]) + " "
    m = re.search("[^א-ת ]*".join("העונה בעת צרה").replace("[^א-ת ]* [^א-ת ]*", "[^א-ת]* "), quiet)
    return quiet.rstrip() + " " + baruch + m.group(0) + ":"


def split_repetition(siddur, sv):
    """Splits each Amidah of shacharit and mincha (and of Mussaf) into the quiet Amidah and, after it, the
    chazan's repetition (חזרת הש"ץ), said only with a minyan: the whole Amidah again, with the Kedusha,
    the chazan's עננו, מודים דרבנן and ברכת כהנים, without what only one praying quietly says (אתה קדוש where
    the chazan says לדור ודור, the quiet עננו, אלהי נצור) and without the notes on mistakes."""
    if sv["id"] not in ("shacharit", "mincha"):
        return
    anenu = None
    out = []
    for p in sv["parts"]:
        out.append(p)
        if not is_amidah(p) or not any(it.get("m") == 1 for it in p["items"]):
            continue
        items = p["items"]
        end = max(i for i, it in enumerate(items)
                  if it["k"] == "p" and "המברךאתעמוישראלבשלום" in compact(it["t"]))
        # אלהי נצור and what follows it up to יהי רצון ... שיבנה בית המקדש (and ושם נעבדך, וערבה).
        close = next(i for i in range(end, len(items)) if items[i]["k"] == "p" and
                     re.search("יהירצוןמלפניך.*(שיבנה|שתבנה)ביתהמקדש", compact(items[i]["t"])))
        while close + 1 < len(items) and bare(items[close + 1]["t"]).startswith(("ושם נעבדך", "וערבה")):
            close += 1
        body, after, tail = items[:end + 1], items[end + 1:close + 1], items[close + 1:]

        # What only one praying alone says, in the body.
        alone = set()
        for i, it in enumerate(body):
            b = bare(it["t"])
            if it["k"] == "i" and b == "ביחיד":
                alone.add(i)
                j = i + 1
                while j < len(body):
                    alone.add(j)
                    if body[j]["k"] == "p" and re.search("(האל|המלך) הקדוש$", bare(body[j]["t"])):
                        break
                    j += 1
                while j + 1 < len(body) and "AYT" in (body[j + 1].get("c") or ""):
                    j += 1
                    alone.add(j)
            # Instructions on mistakes, and a personal prayer for the sick (מי שרוצה להתפלל על החולה).
            if it.get("m", 0) != 1 and (it["k"] in "in" and re.search(r"\bשכח|\bטעה|ששכח|שטעה", b) or
                                        it.get("c") == "FAST" and "היחיד" in b):
                alone.add(i)
            if it["k"] == "i" and b.startswith("מי שרוצה"):
                alone.update((i, i + 1))
            if it["k"] == "p" and b.startswith("עננו") and it.get("m", 0) != 1:
                alone.add(i)
                if i and body[i - 1]["k"] in "in" and body[i - 1].get("c") == "FAST" and body[i - 1].get("m", 0) != 1:
                    alone.add(i - 1)

        # מודים דרבנן, under its heading; some sources print it without marking it as said with a minyan.
        derabanan = set()
        for i, it in enumerate(body):
            if it["k"] == "p" and is_modim_derabanan(it["t"]):
                derabanan.add(i)
                j = i - 1
                while j >= 0 and body[j]["k"] != "p":
                    derabanan.add(j)
                    if body[j]["k"] == "h":
                        break
                    j -= 1

        quiet = [it for i, it in enumerate(body) if it.get("m", 0) != 1 and i not in derabanan and
                 not (it["k"] == "i" and bare(it["t"]) == "ביחיד")]
        chazan = []
        for i, it in enumerate(body):
            if i in alone or it["k"] == "n" and it.get("m", 0) != 1:
                continue
            chazan.append({**it, "m": 1})
            if it["k"] == "i" and it.get("c") == "FAST" and "עננו" in bare(it["t"]) and \
                    not (i + 1 < len(body) and bare(body[i + 1]["t"]).startswith("עננו")):
                anenu = anenu or anenu_for_chazan(siddur)
                chazan.append({"k": "p", "t": anenu, "c": "FAST", "m": 1})

        # After the Amidah: Kaddish after Mussaf goes after the repetition; Avinu Malkeinu and יהי שם of the
        # Edot HaMizrach siddur get parts of their own after it.
        avinu = [it for it in tail if "AVINU_MALKEINU" in (it.get("c") or "")]
        yehi_shem = [it for it in tail if it not in avinu and it.get("c") and "TACHANUN" in it["c"]]
        rest = [it for it in tail if it not in avinu and it not in yehi_shem]
        to_chazan = [it for it in rest if it.get("m") == 1 or bare(it["t"]) in ("קדיש שלם", "קדיש תתקבל")]
        stays = [it for it in rest if it not in to_chazan]

        p["items"] = quiet + [it for it in after if it.get("m", 0) != 1] + stays
        # The chazan ends, as everyone does, with יהיו לרצון.
        chazan += [{**it, "m": 1} for it in after[:1] if bare(it["t"]).startswith("יהיו לרצון")]
        chazan += [{**it, "m": 1} for it in to_chazan + [it for it in after if it.get("m") == 1]]
        chazan = within_repetition(chazan)
        chazan[0] = {k: v for k, v in chazan[0].items() if k != "g"}
        title = REPETITION if p["title"] == "עמידה" else REPETITION + " למוסף"
        rep = {"title": title, "items": chazan, "m": 1}
        if p.get("c"):
            rep["c"] = p["c"]
        out.append(rep)
        if avinu:
            out.append({"title": "אבינו מלכנו", "c": "AYT&AVINU_MALKEINU", "items": avinu})
        if yehi_shem:
            out.append({"title": "יהי שם", "c": yehi_shem[0]["c"], "items": yehi_shem})
    sv["parts"] = out


def letters(word):
    """A regex for a word written with or without vowel points and cantillation."""
    return "[֑-ׇ]*".join(word) + "[֑-ׇ]*"


AYT_NOTE = re.compile(r'(?:<small>)?\((?:<small>)?בעשי"ת(?:</small>)?\s*([^()]*?)\)(?:</small>)?')
OSEH = "(?:" + letters("עושה") + "|" + letters("עשה") + ")"
SHALOM = letters("שלום")


def on(cond, text):
    return f'<if c="{cond}">{text}</if>'


def inline_conditions(html):
    """Words said only on some days, printed in the middle of a sentence in parentheses ("(בעשי"ת הַשָּׁלוֹם)",
    "(לשבת ...)"), become <if c="..."> marks that the app resolves for the day; the words they replace are
    marked with the negated condition."""
    def ayt(m, text):
        said = m.group(1).strip()
        b = bare(said)
        before, after = text[:m.start()], text[m.end():]
        if b == "השלום":
            w = re.search("(" + SHALOM + r")\s*$", before)
            if w and re.search(OSEH + r"\s*$", before[:w.start()]):  # עושה שלום (בעשי"ת השלום)
                return before[:w.start()] + on("!AYT", w.group(1)) + on("AYT", said) + " " + after.lstrip()
            w = re.match(r"\s*(" + SHALOM + ")", after)
            if w and re.search(OSEH + r"\s*$", before):  # עשה (בעשי"ת השלום) שלום
                return before + on("AYT", said) + on("!AYT", w.group(1)) + after[w.end():]
        if b == "ולעלא מכל":  # לעלא (בעשי"ת ולעלא מכל) מן כל ברכתא
            w = re.match(r"\s*(" + letters("מן") + r"[\s־]*" + letters("כל") + ")", after)
            if w:
                return before + on("AYT", said) + on("!AYT", w.group(1)) + after[w.end():]
        if b == "לעלא לעלא מכל":  # לעלא מן כל (בעשי"ת לעלא לעלא מכל) ברכתא
            w = re.search("(" + letters("לעלא") + r"\s*" + letters("מן") + r"[\s־]*" + letters("כל") + r"־?)\s*$", before)
            if w:
                return before[:w.start()] + on("!AYT", w.group(1)) + on("AYT", said) + " " + after.lstrip()
        sys.exit("unknown בעשי\"ת addition: " + text[max(0, m.start() - 60):m.end() + 40])

    while (m := AYT_NOTE.search(html)):
        html = ayt(m, html)
    # On Shabbat or Yom Tov: added words only.
    day = re.compile(r'(?:<small>\s*)*\((?:<b>)?(?:<small>)?(לשבת|בשבת|ביו"ט|בסוכה):?(?:</small>)?(?:</b>)?\s*(.*?)\)(?:\s*</small>)*')
    def shabbat(m):
        said = re.sub(r"</?b>", "", m.group(2)).strip()
        return on({"ביו\"ט": "YOM_TOV", "בסוכה": "SUKKOT"}.get(m.group(1), "SHABBAT"), said)
    return day.sub(shabbat, html)


# Source references and kavanot printed in the text of Edot HaMizrach, without vowels: (תהילים קמ״ה:א׳-ב׳),
# (בא"ח וירא ו'), (קר"ע שט"ן). Shown small and grey, as instructions are.
REFERENCE = re.compile(r'\((?:תהילים|תהלים|דברים|במדבר|שמות|בראשית|ויקרא|דניאל|בא"ח|כה״ח|כה"ח|ח"ג|יכוין|ר"ת|כמספר|בליל|ב\' פעמים|יהוה)[^()ְ-ּ]*\)'
                       r'|\((?:[א-ת]+["״][א-ת]+ ?){1,3}\)')


def small_references(html):
    out, last = [], 0
    for m in REFERENCE.finditer(html):
        opened = html[:m.start()].count("<small>") - html[:m.start()].count("</small>")
        out.append(html[last:m.start()])
        out.append(m.group(0) if opened > 0 else "<small>" + m.group(0) + "</small>")
        last = m.end()
    return "".join(out) + html[last:]


# Words some communities say and others do not, printed in parentheses by the source; per nusach, whether this
# siddur says the word (the parentheses are dropped) or not (the word is dropped). A third element: dropped also
# where another source prints the same words without parentheses (Mussaf). A fourth: only after this word.
# A letter added to the next word, as "(וְ)עַל כֵּן", is written "ו-" with the words it is added to.
VARIANTS = {
    "siddur_sefard.json": [("בית", True), ("קץ", False), ("ברוב עוז ושלום", False, True), ("יחד", True), ("וכל טוב", False), ("נא", False, False, "איה"), ("נא", True, False, "רחם"), ("ו-", True, "על כן"), ("לעולם ועד", False, False, "אבותינו")],
    "siddur_ashkenaz.json": [],
    "siddur_mizrach.json": [],
}


def variants(html, name):
    for word, said, *more in VARIANTS.get(name, []):
        if word.endswith("-"):
            letter = r"\((?:<[^>]+>)*(" + letters(word[:-1]) + r")(?:<[^>]+>)*\)"
            nxt = r"(?=" + r"\s*".join(letters(w) for w in more[0].split()) + ")"
            html = re.sub(letter + nxt, lambda m: m.group(1) if said else "", html)
            continue
        everywhere, after = (more + [False, None])[:2]
        before = "(" + letters(after) + r")" if after else "()"
        inner = r"\(((?:<[^>]+>)*" + r"\s*".join(letters(w) for w in word.split()) + r"(?:<[^>]+>)*)\)"
        for wrapped in (r"\s*<small>\s*" + inner + r"\s*</small>\s*", r"\s*" + inner + r"\s*"):  # (נא) small or not
            html = re.sub(before + wrapped, lambda m: m.group(1) + (" " + m.group(2) + " " if said else " "), html)
        if said:  # full size, as the rest of the prayer
            words = r"\s*".join(letters(w) for w in word.split())
            html = re.sub(r"<small>\s*(" + words + r")\s*</small>", r" \1 ", html)
        if not said and everywhere:
            spelled = lambda w: "".join(f"(?:{ch}[֑-ׇ]*)?" if ch in "וי" else ch + "[֑-ׇ]*" for ch in w)  # ברוב / ברב
            plain = r",?\s*" + r"\s*".join(spelled(w) for w in word.split()) + r"(?=[\s.:,]|$)"
            html = re.sub(plain, "", html)
    html = re.sub(r"<small>\s*</small>", " ", html)
    return re.sub(r" +([.:,])", r"\1", re.sub(r"(?<=\S)  +(?=\S)", " ", html))


def write(siddur, name):
    """Writes app/src/main/assets/<name> and prints a summary."""
    out = os.path.join(ROOT, "app", "src", "main", "assets", name)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    for sv in siddur["services"]:
        # Never shown: the app has no wedding meal or house of mourning, and on Chol HaMoed one no longer
        # (or not yet) says משיב הרוח.
        sv["parts"] = [p for p in sv["parts"] if p.get("c") != "WEDDING"]
        for p in sv["parts"]:
            p["items"] = [it for it in p["items"] if it.get("c") != "MOURNER"]
            if p["title"] == "מזמור לבית האבל וקדיש":  # the Kaddish after שיר של יום stays
                p["title"] = "קדיש יתום"
            if p["title"] == "מוסף לחול המועד":
                p["items"] = [it for it in p["items"] if it.get("c") != "MASHIV"]
            plain_notes_and_seasons(p["items"])
            mark_kedusha_end(p["items"])
            mark_gaps(p["items"])
            if sv["id"] in ("shacharit", "mincha", "arvit"):
                mark_minyan(p)
            # After mark_minyan, so the heading is hidden with the passage when praying alone.
            mark_modim_derabanan(p["items"])
            for it in p["items"]:
                if it["k"] == "p" and bare(it["t"]).replace(" ", "") == "ישלצרףאלהיכםלאמת":  # an instruction, printed as prayer
                    # What the chazan repeats aloud follows, under "שליח ציבור:", with a minyan.
                    it.update(k="i", t='צריך לצרף את המילה "אֱמֶת" ל"ה\' אלהיכם":')
                if it["k"] in "in":
                    it["t"] = modern_spelling(it["t"])
                it["t"] = gender_slash(it["t"])
                if it["k"] == "p":
                    it["t"] = variants(small_references(inline_conditions(it["t"])), name)
                    if name == "siddur_sefard.json":  # ועל כן in every עלינו, as Shacharit and Mincha print it
                        it["t"] = re.sub(r"^((?:<[^>]+>|\s)*)(" + letters("על") + r"\s+" + letters("כן") + r"\s+" +
                                         letters("נקוה") + ")", r"\1וְ\2", it["t"])
                    if sv["id"] in ("shacharit", "mincha", "arvit"):  # weekday prayers only: no Shabbat words
                        it["t"] = re.sub(r'\s*<if c="(SHABBAT|YOM_TOV)">.*?</if>\s*', " ", it["t"])
                        it["t"] = re.sub(r" +([.:,])", r"\1", it["t"])
                if it["k"] == "h" and it["t"].strip() == "צדיקים":
                    it["t"] = "על הצדיקים"
        split_repetition(siddur, sv)
    public_domain.apply(siddur, name)
    kaddish.speakers(siddur, name)
    if name == "siddur_sefard.json":
        kaddish.sefard_arvit(siddur)
    # A meteg right after a tsere looks like a segol in the phone's font: none in דברי אלה (ושמתם, והיו).
    for sv in siddur["services"]:
        for p in sv["parts"]:
            for it in p["items"]:
                it["t"] = re.sub("(\u05D1\u05B8\u05E8\u05B7\u05D9 \u05D0\u05B5)\u05BD(\u05DC)", r"\1\2", it["t"])
    with open(out, "w", encoding="utf-8") as f:
        json.dump(siddur, f, ensure_ascii=False, separators=(",", ":"))
    for s in siddur["services"]:
        kinds = {}
        for p in s["parts"]:
            for it in p["items"]:
                kinds[it["k"]] = kinds.get(it["k"], 0) + 1
        print(s["title"], len(s["parts"]), "parts", kinds)
    print("wrote", out, os.path.getsize(out), "bytes")
