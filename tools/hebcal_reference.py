#!/usr/bin/env python3
"""Downloads ten years of weekday Torah readings from Hebcal (hebcal.com) into
app/src/test/resources/hebcal_readings.json, as reference data for ReadingsTest.

Usage:
  python3 tools/hebcal_reference.py

Each date maps to the reading keys the app uses (DayRules.readingKey):
  P1..P54    Monday/Thursday: the start of the parasha (Torah order)
  RC, CHn, RC+CHn, PURIM, FAST, TB
  PES1..PES5 Chol HaMoed Pesach: שור או כשב, קדש לי, אם כסף, פסל לך, במדבר סיני
  SUKabcd    Chol HaMoed Sukkot: the day whose sacrifice each of the four aliyot reads
  M:FAST     the fast-day Mincha reading
  SHUSHAN    Shushan Purim, read in Jerusalem only
"""
import json
import os
import sys
import time
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "test", "resources", "hebcal_readings.json")

PARSHIYOT = [
    "Bereshit", "Noach", "Lech-Lecha", "Vayera", "Chayei Sara", "Toldot", "Vayetzei", "Vayishlach",
    "Vayeshev", "Miketz", "Vayigash", "Vayechi", "Shemot", "Vaera", "Bo", "Beshalach", "Yitro",
    "Mishpatim", "Terumah", "Tetzaveh", "Ki Tisa", "Vayakhel", "Pekudei", "Vayikra", "Tzav", "Shmini",
    "Tazria", "Metzora", "Achrei Mot", "Kedoshim", "Emor", "Behar", "Bechukotai", "Bamidbar", "Nasso",
    "Beha'alotcha", "Sh'lach", "Korach", "Chukat", "Balak", "Pinchas", "Matot", "Masei", "Devarim",
    "Vaetchanan", "Eikev", "Re'eh", "Shoftim", "Ki Teitzei", "Ki Tavo", "Nitzavim", "Vayeilech",
    "Ha'azinu", "Vezot Haberakhah",
]
PESACH = {"Leviticus 22:26": 1, "Exodus 13:1": 2, "Exodus 22:24": 3, "Exodus 34:1": 4, "Numbers 9:1": 5}
SUKKOT_DAY = {"29:17": 2, "29:20": 3, "29:23": 4, "29:26": 5, "29:29": 6, "29:32": 7}
FASTS = ("Tzom Gedaliah", "Asara B'Tevet", "Ta'anit Esther", "Tzom Tammuz")


def fetch(start, end, israel):
    url = (f"https://www.hebcal.com/leyning?cfg=json&start={start}&end={end}"
           f"&i={'on' if israel else 'off'}")
    with urllib.request.urlopen(url, timeout=60) as r:
        return json.load(r)["items"]


def key(item):
    name = item["name"]["en"]
    summary = item.get("summary", "")
    if item["type"] == "weekday":
        first = name.split("-")[0] if name.startswith(("Vayakhel-", "Tazria-", "Achrei Mot-", "Behar-",
                                                       "Chukat-", "Matot-", "Nitzavim-")) else name
        return f"P{PARSHIYOT.index(first) + 1}"
    if item["type"] != "holiday":
        return None
    if "(Mincha)" in name:
        return "M:FAST" if name.startswith(FASTS + ("Tish'a B'Av",)) else None
    if name.startswith(FASTS):
        return "FAST"
    if name.startswith("Tish'a B'Av"):
        return "TB"
    if name == "Purim":
        return "PURIM"
    if name == "Shushan Purim":
        return "SHUSHAN"  # Jerusalem only; elsewhere the day's ordinary reading
    if name.startswith("Chanukah"):
        day = int(name.split("Day ")[1][0]) if "Day " in name else None
        rc = summary.startswith("Numbers 28:1-15")
        return f"RC+CH{day}" if rc else f"CH{day}"
    if name.startswith("Rosh Chodesh"):
        return "RC"
    if name.startswith("Pesach") and "CH''M" in name or "Pesach Chol ha-Moed" in name:
        for ref, n in PESACH.items():
            if summary.startswith(ref):
                return f"PES{n}"
    if name.startswith("Sukkot") and ("CH''M" in name or "Chol ha-Moed" in name or "Hoshana" in name):
        aliyot = item.get("fullkriyah") or {}
        days = [SUKKOT_DAY.get(aliyot[a]["b"]) for a in ("1", "2", "3", "4")]
        return "SUK" + "".join(str(d) for d in days)
    return None


def ranges():
    """September 2026 to August 2036, four months at a time: Hebcal answers only a few months per request."""
    for year in range(2026, 2036):
        yield f"{year}-09-01", f"{year}-12-31"
        yield f"{year + 1}-01-01", f"{year + 1}-04-30"
        yield f"{year + 1}-05-01", f"{year + 1}-08-31"


def main():
    out = {}
    for israel in (True, False):
        table = {}
        unknown = set()
        for start, end in ranges():
            for item in fetch(start, end, israel):
                k = key(item)
                if k is None:
                    if item["type"] == "holiday":
                        unknown.add(item["name"]["en"])
                    continue
                table.setdefault(item["date"], []).append(k)
            time.sleep(0.5)
        out["israel" if israel else "diaspora"] = dict(sorted(table.items()))
        print("israel" if israel else "diaspora", len(table), "dates; ignored:", sorted(unknown), file=sys.stderr)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, indent=0, sort_keys=True)
    print("wrote", OUT)


main()
