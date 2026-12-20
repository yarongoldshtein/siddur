"""Who says each Kaddish, and Sefard's Arvit ending: run on the finished text, after the public-domain overlay."""
import re

_MARKS = re.compile("[\u0591-\u05C7]")
_PREFIX = re.compile(r"^[^:]{0,15}:\s*")  # a speaker before the words, as "חזן:"
# The lines a Kaddish goes on with, after יתגדל.
_GOES_ON = ("בעלמא", "יהא שמה", "יתברך", "לעלא", "תתקבל", "יהא שלמא", "עשה שלום", "עושה שלום", "על ישראל")
# An instruction that already says who says the Kaddish.
_SPEAKER = re.compile('חזן|ש"ץ|שליח הציבור|אבל|העולה|הקורא|האומר')


def _bare(html):
    return _PREFIX.sub("", _MARKS.sub("", re.sub("<[^>]*>", "", html)).strip())


def _line(kind, mizrach, conditional, in_reading):
    if kind == "חצי":
        return "בעל הקורא אומר חצי קדיש:" if in_reading else "שליח הציבור אומר חצי קדיש:"
    if kind == "שלם":
        # Half on some days (Chanukah, Motzaei Shabbat): the type is in the note.
        return "שליח הציבור אומר קדיש:" if conditional else "שליח הציבור אומר קדיש שלם:"
    if kind == "דרבנן":
        return 'האבלים אומרים קדיש "על ישראל":' if mizrach else "האבלים אומרים קדיש דרבנן:"
    return 'האבלים אומרים קדיש "יהא שלמא":' if mizrach else "האבלים אומרים קדיש יתום:"


def speakers(siddur, name):
    """Before every Kaddish, a line saying who says it: the chazan, or the mourners."""
    mizrach = "mizrach" in name
    for sv in siddur["services"]:
        for p in sv["parts"]:
            its = p["items"]
            i = 0
            while i < len(its):
                it = its[i]
                if it["k"] != "p" or not _bare(it["t"]).startswith("יתגדל"):
                    i += 1
                    continue
                end = i + 1
                while end < len(its) and (its[end]["k"] != "p" or _bare(its[end]["t"]).startswith(_GOES_ON)):
                    end += 1
                body = [x for x in its[i:end] if x["k"] == "p"]
                words = " ".join(_bare(x["t"]) for x in body)
                kind = "שלם" if "תתקבל" in words else "דרבנן" if "רבנן" in words else "יתום" if "שלמא" in words else "חצי"
                conditional = any(x.get("c") for x in body if _bare(x["t"]).startswith("תתקבל"))
                line = _line(kind, mizrach, conditional, p["title"] == "קריאת התורה")
                start = i
                while start > 0 and its[start - 1]["k"] != "p":
                    start -= 1
                said = [x for x in its[start:i] if x["k"] == "i"]
                if not any(_SPEAKER.search(x["t"]) for x in said):
                    named = [x for x in said if "קדיש" in x["t"]]
                    if named:
                        named[-1]["t"] = line
                        if it.get("m"):
                            named[-1]["m"] = it["m"]
                    else:
                        new = {"k": "i", "t": line}
                        for key in ("c", "m", "g"):
                            if it.get(key):
                                new[key] = it[key]
                        it.pop("g", None)
                        its.insert(i, new)
                        end += 1
                i = end


def sefard_arvit(siddur):
    """ברכו after Arvit as a part of its own, said by the one who said Kaddish; no note on שיר למעלות."""
    arvit = next(sv for sv in siddur["services"] if sv["id"] == "arvit")
    parts = arvit["parts"]
    for p in parts:
        p["items"] = [it for it in p["items"] if not it["t"].startswith("מקצת הקהילות בארץ ישראל מוסיפות")]
    at = next(i for i, p in enumerate(parts) if p["title"] == "עלינו")
    alenu = parts[at]["items"]
    assert _bare(alenu[0]["t"]).startswith("ברכו") and _bare(alenu[1]["t"]).startswith("ברוך"), "ברכו moved"
    barchu = alenu[:2]
    del alenu[:2]
    for it in barchu:
        it.pop("c", None)
        it.pop("g", None)
    barchu[0]["t"] = barchu[0]["t"].replace("<small>חזן:</small>", "<small>האומר קדיש:</small>")
    barchu[1]["t"] = barchu[1]["t"].replace("<small>קהל וחזן:</small>", "<small>הקהל, ואחריו האומר קדיש:</small>")
    intro = {"k": "i", "t": 'נוהגים שהאומר קדיש מוסיף "ברכו":', "g": 1, "m": 1}
    parts.insert(at, {"title": "ברכו", "items": [intro] + barchu, "c": "!MOTZASH", "m": 1})
