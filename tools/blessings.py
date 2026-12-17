"""The blessings besides the three services, for every nusach: ברכת המזון, ברכה מעין שלוש, בורא נפשות,
אשר יצר and תפילת הדרך. Each build script adds them with blessing_services().

The day's additions are separate paragraphs with a condition, as in the services. The flags (DayRules.kt) are for
the Hebrew day of the meal: from sunset on, the next day. Which food the blessing is over (מעין שלוש) is always on,
so all three versions are shown, each with its label.
"""
import unicodedata

from siddur_common import *  # noqa: F401,F403

EDOT = "Siddur Edot HaMizrach"
SHALIEHSABOO = "Shaliehsaboo Edition"
DAAT = "Daat Siddur Ashkenaz"

LEAD = re.compile(r"^\s*((?:<small>\s*)+)(.*?)((?:\s*</small>)+)\s*")


def strip_label(html):
    """Drops the short instruction that opens a day's addition, such as <small>לר"ח:</small>: the app shows a label."""
    m = LEAD.match(html)
    if m:
        label = plain(m.group(2)).strip().strip("()").strip()
        if label and len(label) <= 30 and (label.endswith((":", "—")) or pointed_ratio(m.group(2)) < 0.3):
            rest = html[m.end():]
            extra = m.group(3).count("</small>") - m.group(1).count("<small>")
            for _ in range(-extra if extra < 0 else 0):
                rest = re.sub(r"\s*</small>\s*$", "", rest)
            html = rest
    return html.strip()


WIDE = re.compile("[\uFB1D-\uFB4F]")  # letters with points as one presentation-form character, as Daat prints some


def raw(section, version, book, n):
    html = clean(str(flatten(fetch(section, version, book))[n]))
    return WIDE.sub(lambda m: unicodedata.normalize("NFKC", m.group()), html)


def p(html, cond=None, quiet=False):
    it = item("p", unwrap(html.strip()), cond)
    if quiet:
        it["q"] = 1
    return it


def i(text, cond=None):
    return item("i", text, cond)


def loose(words):
    """A pattern for these words with any points between their letters."""
    return r"[\u0591-\u05C7]*".join(re.escape(c) for c in words) + r"[\u0591-\u05C7]*"


def without(html, *phrases):
    """תפילת הדרך without words this app doesn't say, each found once."""
    for words in phrases:
        new = re.sub(r"\s*" + loose(words), "", html, count=1)
        if new == html:
            sys.exit(f"Traveler's Prayer: no {words}")
        html = new
    return html


def migdol(html, cond):
    """הרחמן... מגדיל ישועות מלכו (on some days: מגדול): the day's word only, as two versions."""
    m = re.search(r"\s*\(<small>[^<]*</small>\s*([^()]*?)\)", html)
    word = re.sub(r"[\u0591-\u05AF]", "", m.group(1).split()[0])
    weekday = html[:m.start()] + html[m.end():]
    first = re.search(loose("מגדיל"), weekday)
    festive = weekday[:first.start()] + word + weekday[first.end():]
    return [p(weekday, "!" + cond, quiet=True), p(festive, cond, quiet=True)]


def forgot_instruction():
    return i("מי ששכח לומר רצה או יעלה ויבוא, ונזכר אחרי שסיים את ברכת בונה ירושלים ולפני שהתחיל את ברכת הטוב והמטיב, "
             "אומר כאן:")


ZIMUN_OPEN = "כששלושה או יותר אכלו יחד, אחד מהם מזמן:"


# ---------------------------------------------------------------- Sefard
def sefard(asher_yatzar):
    BH, B = "Birchat HaMazon, Birchat HaMazon", "Siddur Sefard"
    m = lambda n: raw(BH, METSUDAH, B, n)
    te = lambda n: raw(BH, TORAT_EMET, B, n)
    no_head = lambda n: plain(m(n)).strip()
    hamazon = [
        part("לפני ברכת המזון", [p(m(1), "TACHANUN"), p(m(3), "NO_TACHANUN")]),
        part("זימון", [
            i(ZIMUN_OPEN), i("המזמן אומר:"), p(m(8)), i("המסובים עונים:"), p(m(10)), i("המזמן חוזר:"), p(m(12)),
            i("וממשיך:"), p(m(14)), i("המסובים עונים:"), p(m(16)), i("המזמן חוזר:"), p(m(18)),
            i("ויש מוסיפים:"), p(m(20)),
        ]),
        part("זימון בסעודת נישואין", [
            i("המזמן אומר:"), p(m(23)), i("המסובים עונים:"), p(m(25)), i("המזמן חוזר:"), p(m(27)),
            i("וממשיך:"), p(m(29)), p(m(30)), i("המסובים עונים:"), p(m(32)), i("המזמן חוזר:"), p(m(34)),
        ], cond="WEDDING"),
        part("ברכת הזן", [i(no_head(35)), p(m(36))]),
        part("ברכת הארץ", [
            i(no_head(37)), p(m(38)),
            p(m(40), "ALHANISSIM"), p(m(42), "CHANUKAH"), p(m(44), "PURIM"),
            p(m(45)),
        ]),
        part("בונה ירושלים", [
            p(m(47)),
            p(m(49), "SHABBAT"),
            p(m(51), "YAALEH_MEAL"),
            p(strip_label(m(52)), "RC"), p(strip_label(m(53)), "CHAG_PESACH"),
            p(strip_label(te(54)) + " הַזֶּה", "SHAVUOT"),
            p(strip_label(m(55)), "CHAG_SUKKOT"), p(strip_label(m(56)), "SHEMINI_ATZERET"),
            p(strip_label(m(57)), "ROSH_HASHANA"),
            p(m(59), "YAALEH_MEAL"),
            p(m(61)),
        ]),
        part("מי ששכח רצה או יעלה ויבוא", [
            forgot_instruction(),
            i("בשבת:", "SHABBAT&!RC&!YOM_TOV"), p(m(93), "SHABBAT&!RC&!YOM_TOV", quiet=True),
            i("בראש חודש:", "RC&!SHABBAT"), p(m(95), "RC&!SHABBAT", quiet=True),
            i("בראש חודש שחל בשבת:", "RC&SHABBAT"), p(te(97), "RC&SHABBAT", quiet=True),
            i("ביום טוב:", "YOM_TOV&!SHABBAT&!ROSH_HASHANA"), p(m(99), "YOM_TOV&!SHABBAT&!ROSH_HASHANA", quiet=True),
            i("ביום טוב שחל בשבת:", "YOM_TOV&SHABBAT&!ROSH_HASHANA"), p(m(101), "YOM_TOV&SHABBAT&!ROSH_HASHANA", quiet=True),
            i("בראש השנה:", "ROSH_HASHANA&!SHABBAT"), p(m(103), "ROSH_HASHANA&!SHABBAT", quiet=True),
            i("בראש השנה שחל בשבת:", "ROSH_HASHANA&SHABBAT"), p(m(105), "ROSH_HASHANA&SHABBAT", quiet=True),
        ], cond="FORGOT"),
        part("הטוב והמטיב", [
            p(m(63)), *[p(m(n)) for n in range(64, 71)],
            i("מי שאוכל על שולחן הוריו:"), p(m(72)),
            i("מי שאוכל על שולחן עצמו:"), p(m(74)), p(m(75)),
            i("אורח:"), p(m(77)), p(m(78)),
            p(m(80), "SHABBAT"), p(m(82), "RC"), p(m(84), "YOM_TOV"), p(m(86), "ROSH_HASHANA"), p(m(88), "CHAG_SUKKOT"),
            *migdol(m(89), "MIGDOL"),
            p(m(90)),
        ]),
    ]
    ME, mt = "Blessings, Me'ein Shalosh", lambda n: raw("Blessings, Me'ein Shalosh", TORAT_EMET, B, n)
    holiday = strip_label(mt(11))
    meein = [part("ברכה מעין שלוש", [
        p(mt(2)),
        p(strip_label(mt(5)), "OVER_MEZONOT"), p(strip_label(mt(3)), "OVER_WINE"), p(strip_label(mt(4)), "OVER_FRUIT"),
        p(strip_label(mt(6)), "OVER_BOTH"),
        p(mt(7)),
        p(strip_label(mt(8)), "SHABBAT"), p(strip_label(mt(9)), "RC"), p(strip_label(mt(10)), "ROSH_HASHANA"),
        *festival_days(holiday),
        p(mt(12)),
        p(strip_label(mt(15)), "OVER_MEZONOT"), p(strip_label(mt(13)), "OVER_WINE"), p(strip_label(mt(14)), "OVER_FRUIT"),
        p(strip_label(mt(16)), "OVER_BOTH"),
    ])]
    nefashot = [part("בורא נפשות", [p(raw("Blessings, Borei Nefashot", TORAT_EMET, B, 2))])]
    tr = lambda n: raw("Blessings, Traveler's Prayer", TORAT_EMET, B, n)
    prayer = without(tr(2), "ותדריכנו לשלום", "ותסמכני לשלום,", "ותגמלינו חסדים טובים")
    # In the plural, as the rest of the prayer; robbers and wild animals among the dangers of the world.
    for old, new in (("ותחזירני", "וְתַחְזִירֵנוּ"),
                     ("ואורב ולסטים וחיות רעות בדרך, ומכל מיני פרעניות המתרגשות",
                      "וְאוֹרֵב בַּדֶּרֶךְ, וּמִכָּל מִינֵי לִסְטִים וְחַיּוֹת רָעוֹת הַמִּתְרַגְּשׁוֹת")):
        pattern = r"\s+".join(loose(w) for w in old.split())
        prayer, n = re.subn(pattern, new, prayer)
        if n != 1:
            sys.exit(f"Traveler's Prayer: no {old}")
    derech = [part("תפילת הדרך", [p(prayer)])]
    return services(hamazon, meein, nefashot, asher_yatzar, derech)


def festival_days(html):
    """ושמחנו ביום חג (פלוני) הזה, with each festival's name."""
    names = {"CHAG_PESACH": "חַג הַמַּצּוֹת", "SHAVUOT": "חַג הַשָּׁבֻעוֹת", "CHAG_SUKKOT": "חַג הַסֻּכּוֹת",
             "SHEMINI_ATZERET": "שְׁמִינִי עֲצֶרֶת הֶחָג"}
    m = re.search(r"חַג\s*<small>\s*<small>\(פלוני\)</small>\s*</small>", html)
    return [p(html[:m.start()] + name + html[m.end():], cond) for cond, name in names.items()]


# ---------------------------------------------------------------- Ashkenaz
def ashkenaz(asher_yatzar):
    BH, B = "Berachot, Birkat HaMazon", "Siddur Ashkenaz"
    m = lambda n: raw(BH, METSUDAH, B, n)
    instr = lambda n: plain(unwrap(m(n))).strip()
    hamazon = [
        part("לפני ברכת המזון", [p(m(1), "TACHANUN"), p(m(3), "NO_TACHANUN")]),
        part("זימון", [
            i(instr(4)), i(instr(5)), p(m(6)), i(instr(7)), p(m(8)), i(instr(9)), p(m(10)), i(instr(11)), p(m(12)),
            i(instr(13)), p(m(14)), i(instr(15)), p(m(16)), i(instr(17)), p(m(18)),
            i("ויש המוסיפים:"), p(strip_label(m(19))),
        ]),
        part("ברכת הזן", [i(instr(20)), p(m(21))]),
        part("ברכת הארץ", [
            i(instr(22)), p(m(23)),
            p(m(25), "ALHANISSIM"), p(m(27), "CHANUKAH"), p(m(29), "PURIM"),
            p(m(30)),
        ]),
        part("בונה ירושלים", [
            p(m(32)),
            p(m(34), "SHABBAT"),
            p(m(36), "YAALEH_MEAL"),
            p(strip_label(m(37)), "RC"), p(strip_label(m(38)), "CHAG_PESACH"),
            p(strip_label(m(39)) + " הַזֶּה", "SHAVUOT"),
            p(strip_label(m(40)), "CHAG_SUKKOT"), p(strip_label(m(41)), "SHEMINI_ATZERET"),
            p(strip_label(m(42)), "ROSH_HASHANA"),
            p(m(44), "YAALEH_MEAL"),
            p(m(46)),
        ]),
        part("מי ששכח רצה או יעלה ויבוא", [
            forgot_instruction(),
            i("בשבת:", "SHABBAT&!YOM_TOV"), p(m(78), "SHABBAT&!YOM_TOV", quiet=True),
            i("בראש חודש:", "RC&!SHABBAT"), p(m(80), "RC&!SHABBAT", quiet=True),
            i("ביום טוב:", "YOM_TOV&!SHABBAT&!ROSH_HASHANA"), p(m(82), "YOM_TOV&!SHABBAT&!ROSH_HASHANA", quiet=True),
            i("ביום טוב שחל בשבת:", "YOM_TOV&SHABBAT&!ROSH_HASHANA"), p(m(84), "YOM_TOV&SHABBAT&!ROSH_HASHANA", quiet=True),
            i("בראש השנה:", "ROSH_HASHANA&!SHABBAT"), p(m(86), "ROSH_HASHANA&!SHABBAT", quiet=True),
            i("בראש השנה שחל בשבת:", "ROSH_HASHANA&SHABBAT"), p(m(88), "ROSH_HASHANA&SHABBAT", quiet=True),
        ], cond="FORGOT"),
        part("הטוב והמטיב", [
            p(m(48)), *[p(m(n)) for n in range(49, 56)],
            i(instr(56)), p(m(57)),
            i(instr(58).strip("()")), p(m(59)), p(m(60)),
            p(m(62)), p(m(63)),
            p(m(65), "SHABBAT"), p(m(67), "RC"), p(m(69), "YOM_TOV"), p(m(71), "ROSH_HASHANA"), p(m(73), "CHAG_SUKKOT"),
            *migdol(m(74), "MIGDOL"),
            p(m(75)),
        ]),
    ]
    MS = "Berachot, Birkat Hanehenin, Eating, Brachot Achronot, "
    d = lambda n: raw(MS + "Al Hamichyah", DAAT, B, n)
    middle = [s.strip() for s in d(4).split("\n")]
    # The middle paragraph and, on their own lines, the day's additions; ושמחנו ביום, the festival, and its last words.
    days = {"בשבת:": "SHABBAT", 'בר"ח:': "RC", 'בר"ה:': "ROSH_HASHANA"}
    festivals = {"בפסח:": "CHAG_PESACH", "בשבועות:": "SHAVUOT", "בסוכות:": "CHAG_SUKKOT", "בשמיני עצרת:": "SHEMINI_ATZERET"}
    out, opening, named = [p(middle[0])], None, []
    for line in middle[1:]:
        label = plain(re.match(r"(<small>[^<]*</small>)?", line).group()).strip()
        body = strip_label(line) if label else line
        if label in days:
            out.append(p(body, days[label]))
        elif label.startswith("ביום טוב"):
            opening = body
        elif label in festivals:
            named.append((festivals[label], body))
        elif body.startswith("בְּיוֹם (טוֹב)"):  # after the festival's name
            out += [p(f"{opening} {name} {body}", cond) for cond, name in named]
        else:
            out.append(p(body))
    if not opening or len(named) != 4 or len(out) != 9:
        sys.exit("Al Hamichyah: unexpected middle paragraph")
    meein = [part("ברכה מעין שלוש", [
        p(d(0)), p(strip_label(d(1)), "OVER_MEZONOT"), p(strip_label(d(2)), "OVER_WINE"), p(strip_label(d(3)), "OVER_FRUIT"),
        *out,
        p(strip_label(d(5)), "OVER_MEZONOT"), p(strip_label(d(6)), "OVER_WINE"), p(strip_label(d(7)), "OVER_FRUIT"),
        p(d(8)),
        p(strip_label(d(9)), "OVER_MEZONOT"), p(strip_label(d(10)), "OVER_WINE"), p(strip_label(d(11)), "OVER_FRUIT"),
    ])]
    # Daat writes the Names here with a hyphen, as nowhere else; as in its other texts.
    nefashot = [part("בורא נפשות", [p(raw(MS + "Borei Nefashot", DAAT, B, 4).replace("יְ\u2011יָ", "יְיָ").replace("אֱ\u2011", "אֱ"))])]
    derech = [part("תפילת הדרך", [p(without(raw("Berachot, Tefillat HaDerech", DAAT, B, 0), "ותדריכנו לשלום"))])]
    return services(hamazon, meein, nefashot, asher_yatzar, derech)


# ---------------------------------------------------------------- Edot HaMizrach
def mizrach(asher_yatzar, transform):
    BH = "Post Meal Blessing"
    m = lambda n: transform(raw(BH, SHALIEHSABOO, EDOT, n))
    instr = lambda n: plain(unwrap(m(n))).strip()

    def yom_tov_words(html, cond):
        """בְּיוֹם <small>ביום טוב מוסיפים: טוֹב</small> מִקְרָא: the words of Chol HaMoed and of Yom Tov, as two versions."""
        mm = re.search(r"\s*<small>\s*<small>[^<]*</small>\s*(טוֹב)\s*</small>\s*", html)
        if not mm:
            return [p(strip_label(html), cond)]
        return [p(strip_label(html[:mm.start()] + " " + html[mm.end():]), cond + "&!YOM_TOV"),
                p(strip_label(html[:mm.start()] + " טוֹב " + html[mm.end():]), cond + "&YOM_TOV")]

    forty = m(40).split("\n\n")
    hamazon = [
        part("לפני ברכת המזון", [i(instr(1)), p(m(2)), p(m(3))]),
        part("זימון", [i(instr(4)), i(instr(5)), p(m(6)), i(instr(7)), p(m(8)), i(instr(9)), p(m(10)),
                       i(instr(11)), p(m(12)), i(instr(13)), p(m(14))]),
        part("ברכת הזן", [p(m(15))]),
        part("ברכת הארץ", [p(m(16)), p(m(18), "ALHANISSIM"), p(strip_label(m(19)), "CHANUKAH"),
                           p(re.sub(r"^<small>בפורים אומרים\s*", "<small>", m(20)), "PURIM"), p(m(21))]),
        part("בונה ירושלים", [
            p(m(22)),
            p(m(24), "SHABBAT"),
            p(m(26), "YAALEH_MEAL"),
            p(strip_label(m(27)), "RC"), *yom_tov_words(m(28), "CHAG_PESACH"), *yom_tov_words(m(29), "SHAVUOT"),
            *yom_tov_words(m(30), "ROSH_HASHANA"), *yom_tov_words(m(31), "CHAG_SUKKOT"),
            *yom_tov_words(m(32), "SHEMINI_ATZERET"),
            p(m(33), "YAALEH_MEAL"),
            p(m(34)),
        ]),
        part("מי ששכח רצה או יעלה ויבוא", [
            forgot_instruction(),
            p(m(36)),
            p(strip_label(m(37)), "SHABBAT"), p(strip_label(m(38)), "RC"), p(strip_label(m(39)), "ROSH_HASHANA"),
            p(strip_label(forty[0]), "YOM_TOV&!ROSH_HASHANA"),
            p(forty[1]),
        ], cond="FORGOT"),
        part("הטוב והמטיב", [
            p(m(41)), p(m(42)),
            p(m(44), "SHABBAT"), p(m(46), "RC"), p(m(48), "ROSH_HASHANA"), p(m(50), "CHAG_SUKKOT"),
            p(m(52), "MOADIM"), p(m(54), "YOM_TOV"),
            p(m(55)),
            i("אורח אומר:"), p(strip_label(m(56))),
            p(m(57)),
            *migdol(m(58), "MIGDOL_EM"),
        ]),
    ]
    # Not in this edition: ברכה מעין שלוש from Torat Emet's Siddur Sefard, without ונאכל מפריה ונשבע מטובה, which
    # the Shulchan Aruch (208:10) and the siddurim of Edot HaMizrach don't say.
    S = "Siddur Sefard"
    mt = lambda n: raw("Blessings, Me'ein Shalosh", TORAT_EMET, S, n)
    middle = re.sub(r"\s*" + loose("ונאכל מפריה ונשבע מטובה"), "", mt(7))
    if middle == mt(7):
        sys.exit("Me'ein Shalosh: no ונאכל מפריה")
    meein = [part("ברכה מעין שלוש", [
        p(mt(2)),
        p(strip_label(mt(5)), "OVER_MEZONOT"), p(strip_label(mt(3)), "OVER_WINE"), p(strip_label(mt(4)), "OVER_FRUIT"),
        p(strip_label(mt(6)), "OVER_BOTH"),
        p(middle),
        p(strip_label(mt(8)), "SHABBAT"), p(strip_label(mt(9)), "RC"), p(strip_label(mt(10)), "ROSH_HASHANA"),
        *festival_days(strip_label(mt(11))),
        p(mt(12)),
        p(strip_label(mt(15)), "OVER_MEZONOT"), p(strip_label(mt(13)), "OVER_WINE"), p(strip_label(mt(14)), "OVER_FRUIT"),
        p(strip_label(mt(16)), "OVER_BOTH"),
    ])]
    nefashot = [part("בורא נפשות", [p(transform(raw("Blessings on Enjoyments", SHALIEHSABOO, EDOT, 12)))])]
    tr = lambda n: transform(raw("Assorted Blessings and Prayers, Traveler's Prayer", SHALIEHSABOO, EDOT, n))
    derech = [part("תפילת הדרך", [p(tr(2)), i(plain(unwrap(tr(3))).strip() + ":"), *[p(tr(n)) for n in range(4, 9)]])]
    return services(hamazon, meein, nefashot, asher_yatzar, derech)


def services(hamazon, meein, nefashot, asher_yatzar, derech):
    return [
        {"id": "birkat_hamazon", "title": "ברכת המזון", "parts": hamazon},
        {"id": "meein_shalosh", "title": "ברכה מעין שלוש", "parts": meein},
        {"id": "borei_nefashot", "title": "בורא נפשות", "parts": nefashot},
        {"id": "asher_yatzar", "title": "אשר יצר", "parts": [part("אשר יצר", [dict(asher_yatzar)])]},
        {"id": "tefilat_haderech", "title": "תפילת הדרך", "parts": derech},
    ]


def asher_yatzar_of(siddur):
    """The blessing as this nusach's Shacharit has it."""
    for p_ in siddur["services"][0]["parts"]:
        for it in p_["items"]:
            b = bare(it["t"])
            if it["k"] == "p" and "אשר יצר את" in b[:60] and "בחכמה" in b[:80]:
                return {k: v for k, v in it.items() if k in ("k", "t")}
    sys.exit("no אשר יצר in Shacharit")
