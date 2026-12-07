#!/usr/bin/env python3
"""Builds app/src/main/assets/places.json, the offline list of localities for "הוספת מקום",
from the OpenStreetMap extract of Israel and Palestine (Geofabrik).

Usage:
  pip install osmium
  python3 tools/build_places.py

The extract (about 120 MB) is downloaded once into tools/.cache/. The output holds every
city, town and village with a Hebrew name, as [name, latitude, longitude], cities first.
The data is © OpenStreetMap contributors, available under the Open Database License (ODbL).
"""
import json
import os
import urllib.request

import osmium

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(ROOT, "tools", ".cache")
PBF = os.path.join(CACHE, "israel-and-palestine-latest.osm.pbf")
URL = "https://download.geofabrik.de/asia/israel-and-palestine/israel-and-palestine-latest.osm.pbf"
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "places.json")
RANK = {"city": 0, "town": 1, "village": 2}


def hebrew(s):
    return any("א" <= c <= "ת" for c in s)


class Places(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.found = []

    def node(self, n):
        kind = n.tags.get("place")
        name = n.tags.get("name:he") or n.tags.get("name")
        if kind in RANK and name and hebrew(name):
            # "תל אביב–יפו" uses an en dash; the app searches by letters, so a plain hyphen reads better.
            name = name.replace("–", "-").strip()
            self.found.append((RANK[kind], name, round(n.location.lat, 4), round(n.location.lon, 4)))


def main():
    os.makedirs(CACHE, exist_ok=True)
    if not os.path.exists(PBF):
        print("downloading", URL)
        urllib.request.urlretrieve(URL, PBF)
    handler = Places()
    handler.apply_file(PBF)
    seen = set()
    places = []
    for _, name, lat, lon in sorted(handler.found):
        if name in seen:
            continue
        seen.add(name)
        places.append([name, lat, lon])
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("[\n" + ",\n".join(json.dumps(p, ensure_ascii=False) for p in places) + "\n]\n")
    print("wrote", len(places), "places to", OUT)


main()
